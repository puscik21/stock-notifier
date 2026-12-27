package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.NotificationProvider;
import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeliveryWorker {

    private final DeliveryClaimService claimService;
    private final NotificationProvider notificationProvider;
    private final Clock clock;

    @Scheduled(fixedDelayString = "5s")
    public void deliver() {
        List<ClaimedDelivery> deliveries = claimService.claimNext();
        if (deliveries.isEmpty()) {
            return;
        }
        for (ClaimedDelivery delivery : deliveries) {
            Instant startedAt = Instant.now(clock);
            log.info("Sending delivery of id: {} to recipient: {}", delivery.deliveryId(), delivery.recipient());
            NotificationMessage message = NotificationMessage.builder()
                    .deliveryId(delivery.deliveryId())
                    .ticker(delivery.ticker())
                    .title(delivery.title())
                    .sourceUrl(delivery.sourceUrl())
                    .recipient(delivery.recipient())
                    .build();
            ProvisionResult provisionResult = notificationProvider.provide(message);
            switch (provisionResult) {
                case ProvisionResult.Success ignored ->
                        claimService.saveSuccessfulDelivery(delivery.deliveryId(), startedAt);
                case ProvisionResult.Failed(String providerResponse) ->
                        claimService.saveFailedDelivery(delivery.deliveryId(), startedAt, providerResponse);
            }
        }
    }
}
