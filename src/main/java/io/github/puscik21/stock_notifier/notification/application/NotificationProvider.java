package io.github.puscik21.stock_notifier.notification.application;

public interface NotificationProvider {
    void provide(NotificationMessage message);
}
