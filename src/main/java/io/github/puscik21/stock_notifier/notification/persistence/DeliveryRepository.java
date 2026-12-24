package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.ZoneOffset;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DeliveryRepository {

    private final JdbcClient jdbcClient;

    public DeliverySummary summarizeByNewsEventId(UUID newsEventId) {
        return jdbcClient
                .sql("""
                        SELECT COUNT(*) FILTER (WHERE status = 'PENDING') AS pending,
                               COUNT(*) FILTER (WHERE status = 'SENDING') AS sending,
                               COUNT(*) FILTER (WHERE status = 'SENT') AS sent,
                               COUNT(*) FILTER (WHERE status = 'FAILED') AS failed,
                               COUNT(*) FILTER (WHERE status = 'EXPIRED') AS expired,
                               COUNT(*) AS total
                        FROM delivery
                        WHERE news_event_id = :newsEventId
                        """)
                .param("newsEventId", newsEventId)
                .query(DeliverySummary.class)
                .single();
    }

    public void insert(Delivery delivery) {
        jdbcClient
                .sql("""
                        INSERT INTO delivery (id, news_event_id, recipient, channel, status, next_attempt_at, expires_at)
                        VALUES (:id, :newsEventId, :recipient, :channel, :status, :nextAttemptAt, :expiresAt)
                        """)
                .param("id", delivery.id())
                .param("newsEventId", delivery.newsEventId())
                .param("recipient", delivery.recipient())
                .param("channel", delivery.channel().name())
                .param("status", delivery.status().name())
                .param("nextAttemptAt", delivery.nextAttemptAt().atOffset(ZoneOffset.UTC))
                .param("expiresAt", delivery.expiresAt().atOffset(ZoneOffset.UTC))
                .update();
    }
}
