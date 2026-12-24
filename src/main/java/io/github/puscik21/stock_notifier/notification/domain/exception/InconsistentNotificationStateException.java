package io.github.puscik21.stock_notifier.notification.domain.exception;

public class InconsistentNotificationStateException extends RuntimeException {

    public InconsistentNotificationStateException(String message) {
        super(message);
    }
}
