package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

public class DeliverySummaryFixtures {

    private DeliverySummaryFixtures() {
    }

    @Builder(builderMethodName = "aDeliverySummary")
    public static DeliverySummary deliverySummaryBuilder(
            @Nullable Long pending,
            @Nullable Long sending,
            @Nullable Long sent,
            @Nullable Long failed,
            @Nullable Long expired,
            @Nullable Long total
    ) {
        return new DeliverySummary(
                pending == null ? 0 : pending,
                sending == null ? 0 : sending,
                sent == null ? 0 : sent,
                failed == null ? 0 : failed,
                expired == null ? 0 : expired,
                total == null ? 0 : total
        );
    }
}
