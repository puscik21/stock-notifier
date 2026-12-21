package io.github.puscik21.stock_notifier.notification.domain;

import java.time.Instant;
import java.util.UUID;

public record NewsEvent(
        UUID id,
        UUID idempotencyKey,
        String ticker,
        String title,
        String sourceUrl,
        Instant discoveredAt,
        Instant receivedAt
) {
}