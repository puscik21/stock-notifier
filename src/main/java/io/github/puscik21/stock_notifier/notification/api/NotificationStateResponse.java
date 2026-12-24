package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.application.NotificationState;

public record NotificationStateResponse(
        NewsEventResponse event,
        DeliverySummaryResponse deliveriesStatus,
        String notificationStatus
) {

    public static NotificationStateResponse from(NotificationState state) {
        return new NotificationStateResponse(
                NewsEventResponse.from(state.event()),
                DeliverySummaryResponse.from(state.deliveriesStatus()),
                state.status().name()
        );
    }
}
