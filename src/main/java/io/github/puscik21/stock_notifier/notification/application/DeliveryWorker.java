package io.github.puscik21.stock_notifier.notification.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

// TODO: prepare many workers
@Slf4j
@Component
@RequiredArgsConstructor
public class DeliveryWorker {

    private final DeliveryClaimService claimService;

    @Scheduled(fixedDelayString = "5s")
    public void deliver() {
        List<UUID> deliveryIds = claimService.claimNext();
        if (deliveryIds.isEmpty()) {
            log.info("No deliveries to be sent"); // TODO: remove after tests
            return;
        }
        log.info("Taken for delivery:" + deliveryIds); // TODO: remove after tests
        // TODO: send message to Provider
    }
}
