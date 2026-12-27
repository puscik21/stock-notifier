package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record DeliveryFailureUpdate(
        UUID deliveryId,
        DeliveryStatus status,
        int attemptCount,
        String lockedBy,
        String lastError,
        Instant sentAt,
        Instant nextAttemptAt
        ) {
}
