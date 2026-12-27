package io.github.puscik21.stock_notifier.notification.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class ScheduledDeliveryWorker {

    private final DeliveryWorker deliveryWorker;

    @Scheduled(fixedDelayString = "${notification.worker.poll-delay:PT5S}")
    public void poll() {
        log.info("SCHEDULING ENABLED");
        deliveryWorker.processBatch();
    }
}
