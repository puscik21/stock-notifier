package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;

@Component
@RequiredArgsConstructor
public class DeliveryRetryPolicy {

    private final Clock clock;
    private final Random random;

    public RetryDecision decide(ClaimedDelivery delivery, ProvisionResult result) {
        return switch (result) {
            case ProvisionResult.Success ignored -> new RetryDecision.Skip();
            case ProvisionResult.Timeout ignored -> decideRetry(delivery, "TIMEOUT", null);
            case ProvisionResult.HttpFailure failure -> decideHttpFailure(delivery, failure);
        };
    }

    private RetryDecision decideHttpFailure(ClaimedDelivery delivery, ProvisionResult.HttpFailure failure) {
        var status = HttpStatusCode.valueOf(failure.statusCode());

        if (status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS) || status.is5xxServerError()) {
            return decideRetry(delivery, failure.reason(), failure.retryAfter());
        }
        if (status.is4xxClientError()) {
            return new RetryDecision.PermanentFailure(failure.reason());
        }
        throw new IllegalStateException("Unexpected provider failure status: " + status.value());
    }

    private RetryDecision decideRetry(ClaimedDelivery delivery, String reason, @Nullable Instant retryAfter) {
        int attemptNumber = delivery.attemptCount() + 1;
        if (attemptNumber >= delivery.maxAttempts()) {
            return new RetryDecision.PermanentFailure(reason);
        }

        Instant backoffUntil = Instant.now(clock).plusSeconds(calculateBackoffSeconds(attemptNumber));
        Instant nextAttemptAt = returnLater(backoffUntil, retryAfter);
        if (nextAttemptAt.isBefore(delivery.expiresAt())) {
            return new RetryDecision.Retry(reason, nextAttemptAt);
        }
        return new RetryDecision.Expired(reason);
    }

    private static Instant returnLater(Instant nextAttemptAt, @Nullable Instant retryAfter) {
        if (retryAfter == null) {
            return nextAttemptAt;
        }
        return nextAttemptAt.isAfter(retryAfter) ? nextAttemptAt : retryAfter;
    }

    private long calculateBackoffSeconds(int count) {
        Duration base = switch (count) {
            case 1 -> Duration.ofMinutes(1);
            case 2 -> Duration.ofMinutes(5);
            case 3 -> Duration.ofMinutes(15);
            default -> Duration.ofMinutes(60);
        };
        long baseSeconds = base.getSeconds();
        long spread = baseSeconds / 4;
        long jitter = random.nextLong(-spread, spread + 1);
        return baseSeconds + jitter;
    }
}
