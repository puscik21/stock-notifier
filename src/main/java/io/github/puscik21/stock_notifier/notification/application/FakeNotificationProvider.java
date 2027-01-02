package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "notification.fake-provider", name = "enabled", havingValue = "true")
public class FakeNotificationProvider implements NotificationProvider {
    private final ConcurrentMap<UUID, NotificationMessage> sentMessages = new ConcurrentHashMap<>();

    @Override
    public ProvisionResult provide(NotificationMessage message) {
        if (sentMessages.putIfAbsent(message.deliveryId(), message) == null) {
            log.info("Fake provider accepted delivery {}", message.deliveryId());
        }
        return new ProvisionResult.Success();
    }

    public boolean hasProcessedForDeliveryId(UUID deliveryId) {
        return sentMessages.containsKey(deliveryId);
    }

    public List<NotificationMessage> sentMessages() {
        return List.copyOf(sentMessages.values());
    }
}
