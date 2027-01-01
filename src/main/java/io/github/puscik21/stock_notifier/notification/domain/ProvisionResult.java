package io.github.puscik21.stock_notifier.notification.domain;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

public sealed interface ProvisionResult {

    record Success() implements ProvisionResult {
    }

    // TODO: Probably can be HttpFailure with a proper reason?
    record Timeout() implements ProvisionResult {
    }

    record HttpFailure(int statusCode, String reason, @Nullable Instant retryAfter) implements ProvisionResult {
    }
}
