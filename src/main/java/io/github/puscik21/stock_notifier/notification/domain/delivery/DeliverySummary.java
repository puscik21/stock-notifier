package io.github.puscik21.stock_notifier.notification.domain.delivery;

public record DeliverySummary(
        long pending,
        long sending,
        long sent,
        long failed,
        long expired,
        long total
) {
}
