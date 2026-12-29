package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.DeliveryAttempt;
import io.github.puscik21.stock_notifier.notification.domain.exception.InconsistentNotificationStateException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.ZoneOffset;

@Repository
@RequiredArgsConstructor
public class DeliveryAttemptRepository {

    private final JdbcClient jdbcClient;

    public void addNewAttempt(DeliveryAttempt attempt) {
        int rowsAffected = jdbcClient.sql(
                """
                        INSERT INTO delivery_attempt (delivery_id, attempt_number, started_at, finished_at, outcome, provider_response)
                        VALUES (:deliveryId, :attemptNumber, :startedAt, :finishedAt, :outcome, :providerResponse)
                        """)
                .param("deliveryId", attempt.deliveryId())
                .param("attemptNumber", attempt.attemptNumber())
                .param("startedAt", attempt.startedAt().atOffset(ZoneOffset.UTC))
                .param("finishedAt", attempt.finishedAt().atOffset(ZoneOffset.UTC))
                .param("outcome", attempt.outcome().name())
                .param("providerResponse", attempt.providerResponse())
                .update();
        if (rowsAffected != 1) {
            throw new InconsistentNotificationStateException(
                    "Could not save delivery attempt for deliveryId: " + attempt.deliveryId());
        }
    }
}
