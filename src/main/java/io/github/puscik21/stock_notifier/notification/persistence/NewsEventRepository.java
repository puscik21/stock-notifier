package io.github.puscik21.stock_notifier.notification.persistence;

import io.github.puscik21.stock_notifier.notification.domain.NewsEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class NewsEventRepository {

    private final JdbcClient jdbcClient;

    public Optional<NewsEvent> findById(UUID id) {
        return jdbcClient
                .sql("""
                        SELECT *
                        FROM news_event
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(NewsEvent.class)
                .optional();
    }

    public Optional<UUID> findIdByIdempotencyKey(UUID idempotencyKey) {
        return jdbcClient
                .sql("""
                        SELECT id
                        FROM news_event
                        WHERE idempotency_key = :idempotencyKey
                        """)
                .param("idempotencyKey", idempotencyKey)
                .query(UUID.class)
                .optional();
    }

    public Optional<UUID> insertIfAbsent(NewsEvent event) {
        return jdbcClient
                .sql("""
                        INSERT INTO news_event (id, idempotency_key, ticker, title, source_url, discovered_at, received_at)
                        VALUES (:id, :idempotencyKey, :ticker, :title, :sourceUrl, :discoveredAt, :receivedAt)
                        ON CONFLICT (idempotency_key) DO NOTHING
                        RETURNING id
                        """)
                .param("id", event.id())
                .param("idempotencyKey", event.idempotencyKey())
                .param("ticker", event.ticker())
                .param("title", event.title())
                .param("sourceUrl", event.sourceUrl())
                .param("discoveredAt", event.discoveredAt().atOffset(ZoneOffset.UTC))
                .param("receivedAt", event.receivedAt().atOffset(ZoneOffset.UTC))
                .query(UUID.class)
                .optional();
    }
}
