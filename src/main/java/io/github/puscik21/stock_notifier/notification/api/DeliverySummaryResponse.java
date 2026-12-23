package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;

public record DeliverySummaryResponse(
        long pending,
        long sending,
        long sent,
        long failed,
        long expired,
        long total
) {

    public static DeliverySummaryResponse from(DeliverySummary summary) {
        return new DeliverySummaryResponse(
                summary.pending(),
                summary.sending(),
                summary.sent(),
                summary.failed(),
                summary.expired(),
                summary.total()
        );
    }
}
