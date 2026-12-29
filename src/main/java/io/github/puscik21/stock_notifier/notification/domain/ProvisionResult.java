package io.github.puscik21.stock_notifier.notification.domain;

public sealed interface ProvisionResult {

    record Success() implements ProvisionResult {
    }

    record Timeout() implements ProvisionResult {
    }

    record HttpFailure(int statusCode, String reason) implements ProvisionResult {
    }
}
