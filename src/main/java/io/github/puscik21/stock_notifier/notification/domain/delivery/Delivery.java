package io.github.puscik21.stock_notifier.notification.domain.delivery;

import java.time.Instant;
import java.util.UUID;

public record Delivery(
        UUID id,
        UUID newsEventId,
        String recipient,
        DeliveryChannel channel,
        DeliveryStatus status,
        Instant nextAttemptAt, // TODO: implement usage of that
        Instant expiresAt
) {
}
