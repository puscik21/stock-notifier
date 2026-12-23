package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.domain.NewsEvent;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;

public record NotificationStateResponse(
        NewsEvent event,
        DeliverySummary deliveriesStatus,
        String notificationStatus
) {
}
