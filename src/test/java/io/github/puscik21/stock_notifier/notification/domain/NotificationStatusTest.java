package io.github.puscik21.stock_notifier.notification.domain;

import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import org.junit.jupiter.api.Test;

import static io.github.puscik21.stock_notifier.notification.domain.NotificationStatus.*;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class NotificationStatusTest {

    @Test
    void shouldReturnInProgressForPending() {
        // given
        DeliverySummary deliverySummary = DeliverySummaryFixtures
                .aDeliverySummary()
                .pending(1L)
                .sent(1L)
                .failed(1L)
                .expired(1L)
                .build();

        // when
        NotificationStatus status = NotificationStatus.fromDeliverySummary(deliverySummary);

        // then
        assertThat(status).isEqualTo(IN_PROGRESS);
    }

    @Test
    void shouldReturnInProgressForSending() {
        // given
        DeliverySummary deliverySummary = DeliverySummaryFixtures
                .aDeliverySummary()
                .sending(1L)
                .sent(1L)
                .failed(1L)
                .expired(1L)
                .build();

        // when
        NotificationStatus status = NotificationStatus.fromDeliverySummary(deliverySummary);

        // then
        assertThat(status).isEqualTo(IN_PROGRESS);
    }

    @Test
    void shouldReturnFailedForNoSentWhenNotInProgressAndNoneWereSent() {
        // given
        DeliverySummary deliverySummary = DeliverySummaryFixtures
                .aDeliverySummary()
                .failed(1L)
                .expired(1L)
                .build();

        // when
        NotificationStatus status = NotificationStatus.fromDeliverySummary(deliverySummary);

        // then
        assertThat(status).isEqualTo(FAILED);
    }

    @Test
    void shouldReturnCompletedForSentEqualTotal() {
        // given
        DeliverySummary deliverySummary = DeliverySummaryFixtures
                .aDeliverySummary()
                .sent(1L)
                .build();

        // when
        NotificationStatus status = NotificationStatus.fromDeliverySummary(deliverySummary);

        // then
        assertThat(status).isEqualTo(COMPLETED);
    }

    @Test
    void shouldReturnPartiallyCompletedForFailedOrExpiredLeft() {
        // given
        DeliverySummary deliverySummary = DeliverySummaryFixtures
                .aDeliverySummary()
                .sent(1L)
                .failed(1L)
                .expired(1L)
                .build();

        // when
        NotificationStatus status = NotificationStatus.fromDeliverySummary(deliverySummary);

        // then
        assertThat(status).isEqualTo(PARTIALLY_COMPLETED);
    }
}
