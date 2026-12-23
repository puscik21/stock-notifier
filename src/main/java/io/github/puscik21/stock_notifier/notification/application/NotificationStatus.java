package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;

public enum NotificationStatus {
    IN_PROGRESS, COMPLETED, PARTIALLY_COMPLETED, FAILED;

    public static NotificationStatus fromDeliverySummary(DeliverySummary summary) {
        if (summary.sending() > 0 || summary.pending() > 0) {
            return IN_PROGRESS;
        }
        if (summary.sent() == 0) {
            return FAILED;
        }
        if (summary.sent() == summary.total()) {
            return COMPLETED;
        }
        return PARTIALLY_COMPLETED;
    }
}
