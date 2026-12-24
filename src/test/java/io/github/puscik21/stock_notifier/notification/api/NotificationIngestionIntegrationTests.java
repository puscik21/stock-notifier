package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.domain.delivery.Delivery;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static io.github.puscik21.stock_notifier.notification.api.NotificationRequestFixtures.aNotificationRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIngestionIntegrationTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @MockitoSpyBean
    private DeliveryRepository deliveryRepository;

    @Test
    void acceptsNotificationAndCreatesPendingDeliveries() throws Exception {
        // given
        UUID idempotencyKey = UUID.randomUUID();
        String request = aNotificationRequest(idempotencyKey, "Quarterly results");

        // when
        MockHttpServletResponse response = postNotification(request);

        // then
        UUID eventId = findEventId(idempotencyKey);
        assertThat(response.getStatus()).isEqualTo(202);
        assertThat(response.getHeader(HttpHeaders.LOCATION)).isEqualTo("/api/v1/notifications/" + eventId);
        assertThat(response.getContentAsString()).isEmpty();
        assertThat(countDeliveries(eventId)).isEqualTo(2);
        assertThat(findPendingRecipients(eventId)).containsExactlyInAnyOrder("alice@example.test", "bob@example.test");
    }

    @Test
    void returnsExistingEventWhenIdempotencyKeyIsRepeated() throws Exception {
        // given
        UUID idempotencyKey = UUID.randomUUID();
        MockHttpServletResponse firstResponse = postNotification(aNotificationRequest(idempotencyKey, "First title"));

        // when
        MockHttpServletResponse repeatedResponse = postNotification(aNotificationRequest(
                idempotencyKey,
                "Changed title"
        ));

        // then
        assertThat(firstResponse.getStatus()).isEqualTo(202);
        assertThat(repeatedResponse.getStatus()).isEqualTo(202);
        assertThat(repeatedResponse.getHeader(HttpHeaders.LOCATION))
                .isEqualTo(firstResponse.getHeader(HttpHeaders.LOCATION));
        UUID eventId = findEventId(idempotencyKey);
        assertThat(countDeliveries(eventId)).isEqualTo(2);
        assertThat(jdbcClient
                .sql("SELECT title FROM news_event WHERE id = :id")
                .param("id", eventId)
                .query(String.class)
                .single()).isEqualTo("First title");
    }

    @Test
    void persistOneEventWhenSameIdempotencyKeySentAtTheSameTime() throws Exception {
        // given
        UUID idempotencyKey = UUID.randomUUID();

        // when
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch readyLatch = new CountDownLatch(2);
            CountDownLatch startLatch = new CountDownLatch(1);
            Future<MockHttpServletResponse> firstTask = executor.submit(() -> {
                readyLatch.countDown();
                assertThat(startLatch.await(5, TimeUnit.SECONDS)).isTrue();
                return postNotification(aNotificationRequest(idempotencyKey, "Some title"));
            });
            Future<MockHttpServletResponse> secondTask = executor.submit(() -> {
                readyLatch.countDown();
                assertThat(startLatch.await(5, TimeUnit.SECONDS)).isTrue();
                return postNotification(aNotificationRequest(idempotencyKey, "Some title"));
            });
            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            // then
            MockHttpServletResponse firstResponse = firstTask.get(5, TimeUnit.SECONDS);
            MockHttpServletResponse secondResponse = secondTask.get(5, TimeUnit.SECONDS);
            assertThat(firstResponse.getStatus()).isEqualTo(secondResponse.getStatus()).isEqualTo(202);
            assertThat(firstResponse.getHeader(HttpHeaders.LOCATION))
                    .isEqualTo(secondResponse.getHeader(HttpHeaders.LOCATION));
            UUID eventId = findEventId(idempotencyKey); // check if there is only one event
            assertThat(countDeliveries(eventId)).isEqualTo(2);
            assertThat(firstResponse.getHeader(HttpHeaders.LOCATION))
                    .isEqualTo("/api/v1/notifications/" + eventId);
        }
    }

    @Test
    void rejectsNotificationWithoutTicker() throws Exception {
        // given
        UUID idempotencyKey = UUID.randomUUID();
        String request = """
                {
                  "idempotencyKey": "%s",
                  "title": "Quarterly results",
                  "sourceUrl": "https://example.com/nvidia/results",
                  "discoveredAt": "2026-12-19T10:00:00Z"
                }
                """.formatted(idempotencyKey);

        // when
        MockHttpServletResponse response = postNotification(request);

        // then
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        checkNoNewsEventForIdempotencyKey(idempotencyKey);
    }

    @Test
    void rollbackTransactionAfterFailedFanOut() throws Exception {
        // given
        doCallRealMethod()
                .doThrow(new DataIntegrityViolationException("Simulated failure"))
                .when(deliveryRepository)
                .insert(any(Delivery.class));
        UUID idempotencyKey = UUID.randomUUID();
        String request = aNotificationRequest(idempotencyKey, "Quarterly results");

        // when
        MockHttpServletResponse response = postNotification(request);

        // then
        ArgumentCaptor<Delivery> captor = ArgumentCaptor.forClass(Delivery.class);
        verify(deliveryRepository, times(2))
                .insert(captor.capture());
        UUID eventId = captor.getValue().newsEventId();
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(countDeliveries(eventId)).isEqualTo(0);
        checkNoNewsEventForIdempotencyKey(idempotencyKey);
    }

    @Test
    void returnsDeliveryCountsForExistingNotification() throws Exception {
        // given
        UUID idempotencyKey = UUID.randomUUID();
        MockHttpServletResponse accepted = postNotification(aNotificationRequest(idempotencyKey, "Quarterly results"));
        UUID eventId = findEventId(idempotencyKey);
        jdbcClient
                .sql("UPDATE delivery SET status = 'SENT' WHERE news_event_id = :id AND recipient = :recipient")
                .param("id", eventId)
                .param("recipient", "alice@example.test")
                .update();

        // when
        var result = mockMvc.perform(get(accepted.getHeader(HttpHeaders.LOCATION)));

        // then
        result
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.event.id").value(eventId.toString()))
                .andExpect(jsonPath("$.event.title").value("Quarterly results"))
                .andExpect(jsonPath("$.deliveriesStatus.pending").value(1))
                .andExpect(jsonPath("$.deliveriesStatus.sending").value(0))
                .andExpect(jsonPath("$.deliveriesStatus.sent").value(1))
                .andExpect(jsonPath("$.deliveriesStatus.failed").value(0))
                .andExpect(jsonPath("$.deliveriesStatus.expired").value(0))
                .andExpect(jsonPath("$.deliveriesStatus.total").value(2))
                .andExpect(jsonPath("$.notificationStatus").value("IN_PROGRESS"));
    }

    @Test
    void returnsNotFoundForUnknownNotification() throws Exception {
        // given
        UUID unknownId = UUID.randomUUID();

        // when
        var result = mockMvc.perform(get("/api/v1/notifications/{id}", unknownId));

        // then
        result
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Notification not found: " + unknownId));
    }

    private MockHttpServletResponse postNotification(String request) throws Exception {
        return mockMvc
                .perform(post("/api/v1/notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andReturn()
                .getResponse();
    }

    private UUID findEventId(UUID idempotencyKey) {
        return jdbcClient
                .sql("SELECT id FROM news_event WHERE idempotency_key = :idempotencyKey")
                .param("idempotencyKey", idempotencyKey)
                .query(UUID.class)
                .single();
    }

    private List<String> findPendingRecipients(UUID eventId) {
        return jdbcClient
                .sql("SELECT recipient FROM delivery WHERE news_event_id = :id AND status = 'PENDING'")
                .param("id", eventId)
                .query(String.class)
                .list();
    }

    private long countDeliveries(UUID eventId) {
        return jdbcClient
                .sql("SELECT count(*) FROM delivery WHERE news_event_id = :id")
                .param("id", eventId)
                .query(Long.class)
                .single();
    }

    private void checkNoNewsEventForIdempotencyKey(UUID idempotencyKey) {
        assertThat(jdbcClient
                .sql("SELECT id FROM news_event WHERE idempotency_key = :idempotencyKey")
                .param("idempotencyKey", idempotencyKey)
                .query(UUID.class)
                .optional()).isEmpty();
    }
}
