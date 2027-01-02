package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliverySummary;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DeliveryRepository { // TODO: refactor: simplify queries

    @Value("${notification.batch-size:1}")
    private int batchSize;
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

    public List<ClaimedDelivery> lockForWorker() {
        OffsetDateTime now = Instant.now(clock).atOffset(ZoneOffset.UTC);
        List<UUID> lockedIds = jdbcClient
                .sql("""
                        SELECT id
                        FROM delivery
                        WHERE (status = :statusPending AND next_attempt_at <= :now
                        OR status = :statusSending AND locked_until < :now)
                        AND expires_at > :now
                        ORDER BY next_attempt_at, id
                        LIMIT :batchSize
                        FOR UPDATE SKIP LOCKED;
                        """)
                .param("statusPending", DeliveryStatus.PENDING.name())
                .param("statusSending", DeliveryStatus.SENDING.name())
                .param("now", now)
                .param("batchSize", batchSize)
                .query(UUID.class)
                .list()
                .stream()
                .filter(Objects::nonNull) // TODO: rethink if needed
                .toList();

        if (lockedIds.isEmpty()) {
            return List.of();
        }
        updateLockedDelivery(now, lockedIds);
        List<ClaimedDelivery> deliveries = jdbcClient
                .sql("""
                        SELECT
                            d.id AS delivery_id,
                            d.recipient,
                            d.attempt_count,
                            d.max_attempts,
                            d.expires_at,
                            d.locked_by,
                            e.ticker,
                            e.title,
                            e.source_url,
                            e.discovered_at
                        FROM delivery d
                        JOIN news_event e ON e.id = d.news_event_id
                        WHERE d.id IN (:lockedIds)
                        """)
                .param("lockedIds", lockedIds)
                .query(ClaimedDelivery.class)
                .list()
                .stream()
                .filter(Objects::nonNull) // TODO: rethink if needed
                .toList();
        return deliveries;
    }

    private void updateLockedDelivery(OffsetDateTime now, List<UUID> lockedIds) {
        String claimToken = UUID.randomUUID().toString();
        var lockedUntil = now.plusMinutes(5);
        int numberOfUpdates = jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, locked_by = :lockedBy, locked_until = :lockedUntil
                        WHERE id IN (:lockedIds);
                        """)
                .param("lockedIds", lockedIds)
                .param("status", DeliveryStatus.SENDING.name())
                .param("lockedBy", claimToken)
                .param("lockedUntil", lockedUntil)
                .update();

        if (numberOfUpdates != lockedIds.size()) {
            throw new IllegalStateException("Could not update the whole batch of deliveries: " + lockedIds);
        }
    }

    public boolean markDeliveryAsSent(UUID deliveryId, int attemptCount, String lockedBy, Instant sentAt) {
        return jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, attempt_count = :attemptCount, sent_at = :sentAt,
                            locked_by = NULL, locked_until = NULL
                        WHERE id = :deliveryId AND status = 'SENDING' AND locked_by = :lockedBy
                        """)
                .param("status", DeliveryStatus.SENT.name())
                .param("sentAt", sentAt.atOffset(ZoneOffset.UTC))
                .param("attemptCount", attemptCount)
                .param("deliveryId", deliveryId)
                .param("lockedBy", lockedBy)
                .update() == 1;
    }

    public boolean markDeliveryAfterTerminalFailure(
                                                    UUID deliveryId, int attemptCount, String lockedBy, String lastError, DeliveryStatus status
    ) {
        return jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, attempt_count = :attemptCount, last_error = :lastError,
                            locked_by = NULL, locked_until = NULL
                        WHERE id = :deliveryId AND status = 'SENDING' AND locked_by = :lockedBy
                        """)
                .param("status", status.name())
                .param("lastError", lastError)
                .param("attemptCount", attemptCount)
                .param("deliveryId", deliveryId)
                .param("lockedBy", lockedBy)
                .update() == 1;
    }

    public boolean updateDeliveryAfterFailedAttempt(UUID deliveryId, int attemptCount, String lockedBy, String lastError, Instant nextAttemptAt) {
        return jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, attempt_count = :attemptCount, last_error = :lastError, next_attempt_at =:nextAttemptAt,
                            locked_by = NULL, locked_until = NULL
                        WHERE id = :deliveryId AND status = 'SENDING' AND locked_by = :lockedBy
                        """)
                .param("status", DeliveryStatus.PENDING.name())
                .param("lastError", lastError)
                .param("nextAttemptAt", nextAttemptAt.atOffset(ZoneOffset.UTC))
                .param("attemptCount", attemptCount)
                .param("deliveryId", deliveryId)
                .param("lockedBy", lockedBy)
                .update() == 1;
    }

    public int markExpired() {
        OffsetDateTime now = Instant.now(clock).atOffset(ZoneOffset.UTC);
        return jdbcClient
                .sql("""
                        UPDATE delivery
                        SET status = :status, locked_by = NULL, locked_until = NULL
                        WHERE (status = 'PENDING' OR status = 'SENDING' AND locked_until <= :now) AND expires_at <= :now
                        """)
                .param("status", DeliveryStatus.EXPIRED.name())
                .param("now", now)
                .update();
    }
}
