package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.application.DeliveryWorker;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static io.github.puscik21.stock_notifier.notification.api.NotificationRequestFixtures.aNotificationRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
