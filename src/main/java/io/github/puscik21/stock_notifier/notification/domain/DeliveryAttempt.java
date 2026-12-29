package io.github.puscik21.stock_notifier.notification.domain;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record DeliveryAttempt(
        UUID deliveryId,
        int attemptNumber,
        Instant startedAt,
        Instant finishedAt,
        DeliveryOutcome outcome,
        String providerResponse
) {
}
