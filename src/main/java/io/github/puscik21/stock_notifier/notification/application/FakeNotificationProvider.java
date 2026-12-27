package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.NotificationProvider;
import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FakeNotificationProvider implements NotificationProvider {

    @Override
    public ProvisionResult provide(NotificationMessage message) {
        log.info("Received message: {}", message);
        return new ProvisionResult.Success();
    }
}
