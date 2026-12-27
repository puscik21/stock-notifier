package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.NotificationProvider;
import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
public class FakeNotificationProvider implements NotificationProvider {
    Set<UUID> processedMessages = new HashSet<>();

    @Override
    public ProvisionResult provide(NotificationMessage message) {
        log.info("Received message: {}", message);
        return processedMessages.add(message.deliveryId())
                ? new ProvisionResult.Success()
                : new ProvisionResult.Failed("Already processed message with deliveryId: " + message.deliveryId());
    }

    public boolean hasProcessedForDeliveryId(UUID deliveryId) {
        return processedMessages.contains(deliveryId);
    }
}
