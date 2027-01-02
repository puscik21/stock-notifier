package io.github.puscik21.stock_notifier.notification.application;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "notification.worker", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class ScheduledDeliveryWorker {

    private final DeliveryWorker deliveryWorker;

    @Scheduled(fixedDelayString = "${notification.worker.poll-delay:PT5S}")
    public void poll() {
        deliveryWorker.processBatch();
    }

    @Scheduled(fixedRateString = "${notification.worker.expire-delay:PT1H}")
    public void markExpiredDeliveries() {
        deliveryWorker.markExpiredDeliveries();
    }
}
