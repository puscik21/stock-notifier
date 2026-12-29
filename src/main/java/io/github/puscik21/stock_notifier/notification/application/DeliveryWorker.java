package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeliveryWorker {

    private final DeliveryService deliveryService;
    private final Optional<NotificationProvider> notificationProvider;
    private final Clock clock;

    public void processBatch() {
        if (notificationProvider.isEmpty()) {
            return;
        }

        NotificationProvider provider = notificationProvider.get();
        for (ClaimedDelivery delivery : deliveryService.claimNext()) {
            Instant startedAt = Instant.now(clock);
            log.info("Sending delivery of id: {} to recipient: {}", delivery.deliveryId(), delivery.recipient());
            NotificationMessage message = NotificationMessage.builder()
                    .deliveryId(delivery.deliveryId())
                    .ticker(delivery.ticker())
                    .title(delivery.title())
                    .sourceUrl(delivery.sourceUrl())
                    .recipient(delivery.recipient())
                    .build();
            ProvisionResult result = provider.provide(message);
            if (result instanceof ProvisionResult.Success) {
                deliveryService.saveSuccessfulDelivery(delivery, startedAt);
            } else {
                // TODO: Persist failures and release the lease through DeliveryService.
                log.warn("Provider failed for delivery {}", delivery.deliveryId());
            }
        }
    }
}
