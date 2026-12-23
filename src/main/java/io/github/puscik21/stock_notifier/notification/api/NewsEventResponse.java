package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.domain.NewsEvent;

import java.time.Instant;
import java.util.UUID;

public record NewsEventResponse(
        UUID id,
        String ticker,
        String title,
        String sourceUrl,
        Instant discoveredAt,
        Instant receivedAt
) {

    public static NewsEventResponse from(NewsEvent event) {
        return new NewsEventResponse(
                event.id(),
                event.ticker(),
                event.title(),
                event.sourceUrl(),
                event.discoveredAt(),
                event.receivedAt()
        );
    }
}
