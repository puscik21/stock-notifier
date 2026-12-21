package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.ZoneOffset;

@Repository
@RequiredArgsConstructor
public class DeliveryRepository {

    private final JdbcClient jdbcClient;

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
