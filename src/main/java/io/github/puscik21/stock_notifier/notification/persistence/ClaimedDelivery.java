package io.github.puscik21.stock_notifier.notification.persistence;

import java.time.Instant;
import java.util.UUID;

public record ClaimedDelivery(
        UUID deliveryId,
        String recipient,
        int attemptCount,
        String lockedBy,
        String ticker,
        String title,
        String sourceUrl,
        Instant discoveredAt
) {
}
