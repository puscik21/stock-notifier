package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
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
            } else if (result instanceof ProvisionResult.HttpFailure(int statusCode, String reason)) {
                // TODO: Persist failures and release the lease through DeliveryService.
                log.warn("Provider failed for delivery {}", delivery.deliveryId());
                var status = HttpStatus.valueOf(statusCode);
                // TODO: implement rule about max attempts
                if (status.is5xxServerError()) {
                    log.warn(
                            "Could not send delivery of id: {}. Returned status code: {}. \nWill retry, current attempt number is: {}",
                            delivery.deliveryId(), statusCode, delivery.attemptCount()
                    );
                    deliveryService.saveFailedAttemptForRetry(delivery, startedAt, reason);
                    continue;
                } else if (status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
                    log.warn("CHANGE ME: Get Retry-After and implement retry");
                    continue;
                } else if (status.is4xxClientError()) {
                    log.warn(
                            "Could not send delivery of id: {}. Returned status code: {}",
                            delivery.deliveryId(), statusCode
                    );
                    deliveryService.saveFailedDelivery(delivery, startedAt, reason);
                    continue;
                }
                throw new UnsupportedOperationException(
                        "Received ProvisionResult.HttpFailure unexpected status:" + statusCode);
            }
        }
    }
}
