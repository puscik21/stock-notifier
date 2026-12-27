package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.application.DeliveryService;
import io.github.puscik21.stock_notifier.notification.application.DeliveryWorker;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static io.github.puscik21.stock_notifier.notification.api.NotificationRequestFixtures.aNotificationRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@SpringBootTest(properties = "notification.recipients[0]=alice@example.test")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(statements = "TRUNCATE TABLE delivery_attempt, delivery, news_event")
class DeliveryWorkerIntegrationTests {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final String NOTIFICATIONS_PATH = "/api/v1/notifications";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private DeliveryWorker deliveryWorker;

    @Autowired
    private DeliveryService deliveryService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void sendsPendingDeliveryAndRecordsSuccessfulAttempt() throws Exception {
        // given
        String location = createNotification();
        UUID deliveryId = findDeliveryId(location);

        // when
        deliveryWorker.processBatch();

        // then
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.deliveriesStatus.sent").value(1));
        assertThat(jdbcClient
                .sql("""
                        SELECT attempt_number, outcome
                        FROM delivery_attempt
                        WHERE delivery_id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query(RecordedAttempt.class)
                .list()).containsExactly(new RecordedAttempt(1, "SUCCESS"));
    }

    @Test
    void lockedDeliveryShouldNotBeAccessibleForOtherWorkerThread() throws Exception {
        createNotification();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            CountDownLatch claimAcquired = new CountDownLatch(1);
            CountDownLatch allowCommit = new CountDownLatch(1);
            Future<List<ClaimedDelivery>> firstTask = executor.submit(() -> transaction.execute(status -> {
                List<ClaimedDelivery> deliveries = deliveryService.claimNext();
                assertThat(deliveries).hasSize(1);
                claimAcquired.countDown();
                boolean released = Boolean.TRUE.equals(
                        assertDoesNotThrow(() -> allowCommit.await(5, TimeUnit.SECONDS)));
                assertThat(released)
                        .as("Test allows the first transaction to commit after the second transaction claim")
                        .isTrue();
                return deliveries;
            }));

            Future<List<ClaimedDelivery>> secondTask = executor.submit(() -> {
                assertThat(claimAcquired.await(5, TimeUnit.SECONDS)).isTrue();
                List<ClaimedDelivery> deliveries = deliveryService.claimNext();
                allowCommit.countDown();
                return deliveries;
            });

            List<ClaimedDelivery> firstDeliveries = firstTask.get(5, TimeUnit.SECONDS);
            List<ClaimedDelivery> secondDeliveries = secondTask.get(5, TimeUnit.SECONDS);

            assertThat(firstDeliveries).hasSize(1);
            assertThat(secondDeliveries).hasSize(0);
        }
    }

    private String createNotification() throws Exception {
        return mockMvc
                .perform(post(NOTIFICATIONS_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aNotificationRequest(UUID.randomUUID(), "Quarterly results")))
                .andExpect(status().isAccepted())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andReturn()
                .getResponse()
                .getHeader(HttpHeaders.LOCATION);
    }

    private UUID findDeliveryId(String location) {
        UUID eventId = UUID.fromString(location.substring(NOTIFICATIONS_PATH.length() + 1));
        return jdbcClient
                .sql("SELECT id FROM delivery WHERE news_event_id = :eventId")
                .param("eventId", eventId)
                .query(UUID.class)
                .single();
    }

    private record RecordedAttempt(int attemptNumber, String outcome) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
