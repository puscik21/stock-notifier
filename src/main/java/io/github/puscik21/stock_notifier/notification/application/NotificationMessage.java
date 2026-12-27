package io.github.puscik21.stock_notifier.notification.application;

import lombok.Builder;

import java.util.UUID;

@Builder
public record NotificationMessage(
        UUID deliveryId,
        String ticker,
        String title,
        String sourceUrl,
        String recipient
) {
}
