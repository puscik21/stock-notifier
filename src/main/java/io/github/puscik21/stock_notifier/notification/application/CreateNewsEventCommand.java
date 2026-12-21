package io.github.puscik21.stock_notifier.notification.application;

import java.time.Instant;
import java.util.UUID;

public record CreateNewsEventCommand(
        UUID idempotencyKey,
        String ticker,
        String title,
        String sourceUrl,
        Instant discoveredAt
) {
}
