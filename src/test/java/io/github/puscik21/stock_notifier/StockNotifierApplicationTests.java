package io.github.puscik21.stock_notifier;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.puscik21.stock_notifier.notification.application.CreateNewsEventCommand;
import io.github.puscik21.stock_notifier.notification.application.DeliveryWorker;
import io.github.puscik21.stock_notifier.notification.application.NotificationProvider;
import io.github.puscik21.stock_notifier.notification.application.NotificationService;
import io.github.puscik21.stock_notifier.notification.application.ScheduledDeliveryWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

@Testcontainers
@SpringBootTest(properties = "notification.recipients[0]=alice@example.test")
class StockNotifierApplicationTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private DeliveryWorker deliveryWorker;

    @Test
    void createsNotificationSchema() {
        // when & then
        assertThat(jdbcClient.sql("SELECT current_database()").query(String.class).single())
                .isEqualTo(postgres.getDatabaseName());

        assertThat(
                jdbcClient
                        .sql(
                                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")
                        .query(String.class)
                        .list())
                .contains("news_event", "delivery", "delivery_attempt", "flyway_schema_history");
    }

    @Test
    void leavesDeliveryPendingWithoutAProvider() {
        // given
        assertThat(applicationContext.getBeansOfType(NotificationProvider.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(ScheduledDeliveryWorker.class)).isEmpty();
        UUID eventId = notificationService.acceptNotification(new CreateNewsEventCommand(
                UUID.randomUUID(),
                "NVDA",
                "Quarterly results",
                "https://example.com/nvidia/results",
                Instant.parse("2026-12-24T10:00:00Z")
        ));

        // when
        deliveryWorker.processBatch();

        // then
        assertThat(jdbcClient
                .sql("SELECT status FROM delivery WHERE news_event_id = :eventId")
                .param("eventId", eventId)
                .query(String.class)
                .list()).containsExactly("PENDING");
    }
}
