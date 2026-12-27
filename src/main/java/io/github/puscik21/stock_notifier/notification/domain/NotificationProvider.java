package io.github.puscik21.stock_notifier.notification.domain;

import io.github.puscik21.stock_notifier.notification.application.NotificationMessage;

public interface NotificationProvider {
    ProvisionResult provide(NotificationMessage message);
}
