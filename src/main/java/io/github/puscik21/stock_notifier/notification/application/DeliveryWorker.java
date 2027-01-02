package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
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
    private final Optional<NotificationProvider> notificationProvider; // TODO: rethink if Optional is solid solution here
    private final DeliveryRetryPolicy retryPolicy;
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
            RetryDecision decision = retryPolicy.decide(delivery, result);
            switch (decision) {
                case RetryDecision.Skip ignored -> deliveryService.saveSuccessfulDelivery(delivery, startedAt);
                case RetryDecision.Retry(String reason, Instant nextAttemptAt) -> {
                    if (deliveryService.saveFailedAttemptForRetry(delivery, startedAt, reason, nextAttemptAt)) {
                        log.warn("Delivery {} failed on attempt {}; retry scheduled for {}",
                                delivery.deliveryId(), delivery.attemptCount() + 1, nextAttemptAt);
                    }
                }
                case RetryDecision.PermanentFailure(String reason) ->
                    recordTerminalFailure(delivery, startedAt, reason, DeliveryStatus.FAILED);
                case RetryDecision.Expired(String reason) ->
                    recordTerminalFailure(delivery, startedAt, reason, DeliveryStatus.EXPIRED);
            }
        }
    }

    public void markExpiredDeliveries() {
        deliveryService.markExpired();
    }

    private void recordTerminalFailure(ClaimedDelivery delivery, Instant startedAt, String reason, DeliveryStatus status) {
        if (deliveryService.saveTerminalFailure(delivery, startedAt, reason, status)) {
            log.warn("Delivery {} ended as {} after failed attempt {}",
                    delivery.deliveryId(), status, delivery.attemptCount() + 1);
        }
    }
}
