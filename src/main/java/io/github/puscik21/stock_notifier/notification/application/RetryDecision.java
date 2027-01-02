package io.github.puscik21.stock_notifier.notification.application;

import java.time.Instant;

public sealed interface RetryDecision {
    record Skip() implements RetryDecision {
    }

    record PermanentFailure(String reason) implements RetryDecision {
    }

    record Expired(String reason) implements RetryDecision {
    }

    record Retry(String reason, Instant nextAttemptAt) implements RetryDecision {
    }
}
