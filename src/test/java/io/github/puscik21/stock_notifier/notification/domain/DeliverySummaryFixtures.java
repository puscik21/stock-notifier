package io.github.puscik21.stock_notifier.notification.domain;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import lombok.Builder;

public class DeliverySummaryFixtures {

    private DeliverySummaryFixtures() {
    }

    @Builder(builderMethodName = "aDeliverySummary")
    public static DeliverySummary deliverySummaryBuilder(long pending, long sending, long sent, long failed, long expired) {
        return new DeliverySummary(
                pending,
                sending,
                sent,
                failed,
                expired,
                pending + sending + sent + failed + expired
        );
    }
}
