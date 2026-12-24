package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DeliveryRepository {

    private final JdbcClient jdbcClient;
    private final Clock clock;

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

    public Optional<UUID> lockForWorker() {
        OffsetDateTime now = Instant.now(clock).atOffset(ZoneOffset.UTC);
        OffsetDateTime lockFree = now.minusMinutes(5);
        Optional<UUID> lockedId = jdbcClient
                .sql("""
                        SELECT id
                        FROM delivery
                        WHERE status = :status
                          AND next_attempt_at <= :now
                        OR locked_until <= :lockFree
                        ORDER BY next_attempt_at, id
                        LIMIT 1
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("status", DeliveryStatus.PENDING.name())
                .param("now", now)
                .param("lockFree", lockFree)
                .query(UUID.class)
                .optional();

        return lockedId.flatMap(uuid -> updateLockedDelivery(now, uuid));

    }

    private Optional<UUID> updateLockedDelivery(OffsetDateTime now, UUID lockedId) {
        String lockedBy = "test"; // TODO: sent Provider Id
        var lockedUntil = now.plusMinutes(5);
        return jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, locked_by = "lockedBy, locked_until = :lockedUntil,
                        WHERE lockedId = :lockedId;
                        """)
                .param("lockedId", lockedId)
                .param("status", DeliveryStatus.SENDING.name())
                .param("lockedBy", lockedBy)
                .param("lockedUntil", lockedUntil)
                .query(UUID.class)
                .optional();
    }
}
