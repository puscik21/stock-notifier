package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.NewsEvent;
import io.github.puscik21.stock_notifier.notification.domain.NotificationStatus;
import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryChannel;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import io.github.puscik21.stock_notifier.notification.domain.exception.InconsistentNotificationStateException;
import io.github.puscik21.stock_notifier.notification.domain.exception.NotificationNotFoundException;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import io.github.puscik21.stock_notifier.notification.persistence.NewsEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NewsEventRepository newsEventRepository;
    private final DeliveryRepository deliveryRepository;
    private final NotificationProperties properties;
    private final Clock clock;

    @Transactional
    public UUID acceptNotification(CreateNewsEventCommand command) {
        NewsEvent newsEvent = new NewsEvent(
                UUID.randomUUID(),
                command.idempotencyKey(),
                command.ticker(),
                command.title(),
                command.sourceUrl(),
                command.discoveredAt(),
                Instant.now(clock)
        );
        Optional<UUID> insertedEventId = newsEventRepository.insertIfAbsent(newsEvent);
        if (insertedEventId.isPresent()) {
            createDeliveries(newsEvent);
            return insertedEventId.get();
        }
        log.info("Received notification with the same idempotency key, returning existing one");
        return newsEventRepository
                .findIdByIdempotencyKey(newsEvent.idempotencyKey())
                .orElseThrow(() -> new InconsistentNotificationStateException(
                        "Could not find event by the Idempotency Key: " + newsEvent.idempotencyKey()));
    }

    public NotificationState getNotificationState(UUID id) {
        NewsEvent newsEvent = newsEventRepository
                .findById(id)
                .orElseThrow(() -> new NotificationNotFoundException(id));
        DeliverySummary deliveriesStatus = deliveryRepository.summarizeByNewsEventId(id);
        NotificationStatus notificationStatus = NotificationStatus.fromDeliverySummary(deliveriesStatus);
        return new NotificationState(newsEvent, deliveriesStatus, notificationStatus);
    }

    private void createDeliveries(NewsEvent newsEvent) {
        log.info("Preparing deliveries for event: {}", newsEvent);
        // TODO: batch update maybe?
        for (String recipientEmail : properties.recipients()) {
            log.debug("Inserting eventId: '%s' for recipient: '%s'".formatted(newsEvent.id(), recipientEmail));
            Delivery delivery = new Delivery(
                    UUID.randomUUID(),
                    newsEvent.id(),
                    recipientEmail,
                    DeliveryChannel.EMAIL,
                    DeliveryStatus.PENDING,
                    newsEvent.receivedAt(),
                    newsEvent.receivedAt().plus(1, ChronoUnit.DAYS)
            );
            deliveryRepository.insert(delivery);
        }
    }
}
