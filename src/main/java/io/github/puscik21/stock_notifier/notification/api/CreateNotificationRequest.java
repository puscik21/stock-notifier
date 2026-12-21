package io.github.puscik21.stock_notifier.notification.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

public record CreateNotificationRequest(
        @NotNull UUID idempotencyKey,
        @NotBlank String ticker,
        @NotBlank String title,
        @NotBlank String sourceUrl,
        @NotNull Instant discoveredAt
) {
}
