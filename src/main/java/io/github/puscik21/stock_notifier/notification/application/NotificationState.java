package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.NewsEvent;
import io.github.puscik21.stock_notifier.notification.domain.NotificationStatus;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;

public record NotificationState(
        NewsEvent event,
        DeliverySummary deliveriesStatus,
        NotificationStatus status
) {
}
