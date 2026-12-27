package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;

public interface NotificationProvider {
    ProvisionResult provide(NotificationMessage message);
}
