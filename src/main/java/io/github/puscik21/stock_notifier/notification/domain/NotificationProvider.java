package io.github.puscik21.stock_notifier.notification.domain;

public interface NotificationProvider {
    ProvisionResult provide(String message); // TODO: think about better Object than String
}
