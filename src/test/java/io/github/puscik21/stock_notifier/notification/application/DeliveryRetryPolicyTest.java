package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryRetryPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");

    @Mock
    private Random random;

    private DeliveryRetryPolicy retryPolicy;

    @BeforeEach
    void setUp() {
        retryPolicy = new DeliveryRetryPolicy(Clock.fixed(NOW, ZoneOffset.UTC), random);
    }

    @ParameterizedTest
    @CsvSource({"0, 60, -15", "0, 60, 0", "1, 300, 75", "2, 900, 0", "3, 3600, 900"
    })
    void schedulesTimeoutRetryWithJitter(int previousAttempts, long baseSeconds, long jitterSeconds) {
        // given
        long spread = baseSeconds / 4;
        when(random.nextLong(-spread, spread + 1)).thenReturn(jitterSeconds);

        // when
        RetryDecision decision = retryPolicy.decide(
                claimWithPreviousAttempts(previousAttempts),
                new ProvisionResult.Timeout()
        );

        // then
        assertThat(decision).isEqualTo(new RetryDecision.Retry(
                "TIMEOUT",
                NOW.plusSeconds(baseSeconds + jitterSeconds)
        ));
    }

    @Test
    void stopsAfterFifthTimeoutWithoutDrawingJitter() {
        // when
        RetryDecision decision = retryPolicy.decide(claimWithPreviousAttempts(4), new ProvisionResult.Timeout());

        // then
        assertThat(decision).isEqualTo(new RetryDecision.PermanentFailure("TIMEOUT"));
        verifyNoInteractions(random);
    }

    @ParameterizedTest
    @CsvSource({"30, 45", "90, 90"})
    void picksLaterOfRetryAfterAndJitteredBackoff(long retryAfterSeconds, long expectedDelaySeconds) {
        // given
        when(random.nextLong(-15, 16)).thenReturn(-15L);
        var failure = new ProvisionResult.HttpFailure(429, "Rate limited", NOW.plusSeconds(retryAfterSeconds));

        // when
        RetryDecision decision = retryPolicy.decide(claimWithPreviousAttempts(0), failure);

        // then
        assertThat(decision).isEqualTo(new RetryDecision.Retry("Rate limited", NOW.plusSeconds(expectedDelaySeconds)));
    }

    @ParameterizedTest
    @CsvSource({"86400", "86401"})
    void expiresDeliveryWhenRetryAfterReachesOrExceedsExpiry(long retryAfterSeconds) {
        // given
        when(random.nextLong(-15, 16)).thenReturn(0L);
        var failure = new ProvisionResult.HttpFailure(429, "Rate limited", NOW.plusSeconds(retryAfterSeconds));

        // when
        RetryDecision decision = retryPolicy.decide(claimWithPreviousAttempts(0), failure);

        // then
        assertThat(decision).isEqualTo(new RetryDecision.Expired("Rate limited"));
    }

    private ClaimedDelivery claimWithPreviousAttempts(int previousAttempts) {
        return new ClaimedDelivery(
                UUID.randomUUID(),
                "alice@example.test",
                previousAttempts,
                5,
                NOW.plusSeconds(86_400),
                "claim-token",
                "ACME",
                "Quarterly results",
                "https://example.test/news",
                NOW
        );
    }
}
