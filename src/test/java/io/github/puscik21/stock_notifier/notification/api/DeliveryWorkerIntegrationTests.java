package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.application.DeliveryService;
import io.github.puscik21.stock_notifier.notification.application.DeliveryWorker;
import io.github.puscik21.stock_notifier.notification.application.FakeNotificationProvider;
import io.github.puscik21.stock_notifier.notification.application.NotificationMessage;
import io.github.puscik21.stock_notifier.notification.domain.ProvisionResult;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static io.github.puscik21.stock_notifier.notification.api.NotificationRequestFixtures.aNotificationRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest(properties = {"notification.recipients[0]=alice@example.test", "notification.batch-size=2"})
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

    @MockitoSpyBean
    private FakeNotificationProvider provider;

    @Autowired
    private DeliveryService deliveryService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean(name = "fixedClock") // using spy, so dont need to setup when() and thenReturn() for mock
    private Clock clock;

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
        assertThat(findAttempts(deliveryId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
        assertThat(jdbcClient
                .sql("""
                        SELECT sent_at
                        FROM delivery
                        WHERE id = :deliveryId AND locked_by IS NULL AND locked_until IS NULL
                        """)
                .param("deliveryId", deliveryId)
                .query(OffsetDateTime.class)
                .single()
                .toInstant()).isEqualTo(NOW);
    }

    @Test
    void recordsPermanentFailureAndSendsRemainingDelivery() throws Exception {
        // given
        createNotification();
        createNotification();
        String reason = "Invalid recipient";
        doReturn(new ProvisionResult.HttpFailure(400, reason, null))
                .doCallRealMethod()
                .when(provider)
                .provide(any(NotificationMessage.class));

        // when
        deliveryWorker.processBatch();

        // then
        ArgumentCaptor<NotificationMessage> messages = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(provider, times(2)).provide(messages.capture());
        UUID failedId = messages.getAllValues().getFirst().deliveryId();
        UUID sentId = messages.getAllValues().getLast().deliveryId();
        assertThat(sentId).isNotEqualTo(failedId);
        assertThat(findAttempts(failedId)).containsExactly(new RecordedAttempt(1, "FAILURE"));
        assertThat(findAttempts(sentId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
        assertThat(jdbcClient
                .sql("""
                        SELECT status, attempt_count, last_error, sent_at, locked_by, locked_until
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", failedId)
                .query()
                .singleRow())
                .containsEntry("status", "FAILED")
                .containsEntry("attempt_count", 1)
                .containsEntry("last_error", reason)
                .containsEntry("sent_at", null)
                .containsEntry("locked_by", null)
                .containsEntry("locked_until", null);
        assertThat(jdbcClient
                .sql("SELECT status FROM delivery WHERE id = :deliveryId")
                .param("deliveryId", sentId)
                .query(String.class)
                .single()).isEqualTo("SENT");
    }

    @Test
    void recordsRetryableFailureAndSendsRemainingDelivery() throws Exception {
        // given
        createNotification();
        createNotification();
        String reason = "Provider unavailable";
        doReturn(new ProvisionResult.HttpFailure(500, reason, null))
                .doCallRealMethod()
                .when(provider)
                .provide(any(NotificationMessage.class));

        // when
        deliveryWorker.processBatch();

        // then
        ArgumentCaptor<NotificationMessage> messages = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(provider, times(2)).provide(messages.capture());
        UUID pendingId = messages.getAllValues().getFirst().deliveryId();
        UUID sentId = messages.getAllValues().getLast().deliveryId();
        assertThat(sentId).isNotEqualTo(pendingId);
        assertThat(findAttempts(pendingId)).containsExactly(new RecordedAttempt(1, "FAILURE"));
        assertThat(findAttempts(sentId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
        assertThat(jdbcClient
                .sql("""
                        SELECT status, attempt_count, last_error, sent_at, locked_by, locked_until
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", pendingId)
                .query()
                .singleRow())
                .containsEntry("status", "PENDING")
                .containsEntry("attempt_count", 1)
                .containsEntry("last_error", reason)
                .containsEntry("sent_at", null)
                .containsEntry("locked_by", null)
                .containsEntry("locked_until", null);
        assertThat(jdbcClient
                .sql("SELECT status FROM delivery WHERE id = :deliveryId")
                .param("deliveryId", sentId)
                .query(String.class)
                .single()).isEqualTo("SENT");
        Instant savedTimestampForRetry = jdbcClient
                .sql("""
                        SELECT next_attempt_at
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", pendingId)
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
        assertThat(savedTimestampForRetry).isBetween(NOW.plusSeconds(45), NOW.plusSeconds(75));
    }

    @Test
    void expiresDeliveryAndRecordsFailureWhenRetryAfterReachesExpiry() throws Exception {
        // given
        UUID deliveryId = findDeliveryId(createNotification());
        String reason = "Rate limited";
        doReturn(new ProvisionResult.HttpFailure(429, reason, NOW.plusSeconds(86_400)))
                .when(provider)
                .provide(any(NotificationMessage.class));

        // when
        deliveryWorker.processBatch();

        // then
        assertThat(jdbcClient
                .sql("""
                        SELECT status, attempt_count, last_error, sent_at, locked_by, locked_until
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query()
                .singleRow())
                .containsEntry("status", "EXPIRED")
                .containsEntry("attempt_count", 1)
                .containsEntry("last_error", reason)
                .containsEntry("sent_at", null)
                .containsEntry("locked_by", null)
                .containsEntry("locked_until", null);
        assertThat(jdbcClient
                .sql("""
                        SELECT attempt_number, outcome, provider_response
                        FROM delivery_attempt
                        WHERE delivery_id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query()
                .singleRow())
                .containsEntry("attempt_number", 1)
                .containsEntry("outcome", "FAILURE")
                .containsEntry("provider_response", reason);
    }

    @Test
    void recordsRetryableFailureAndRetriesWithBackoff() throws Exception {
        // given first attempt failed
        createNotification();
        String reason = "Provider unavailable";
        doReturn(new ProvisionResult.HttpFailure(500, reason, null))
                .doCallRealMethod()
                .when(provider)
                .provide(any(NotificationMessage.class));

        deliveryWorker.processBatch();

        ArgumentCaptor<NotificationMessage> messages = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(provider, times(1)).provide(messages.capture());
        UUID deliveryId = messages.getAllValues().getFirst().deliveryId();
        assertThat(findAttempts(deliveryId)).containsExactly(new RecordedAttempt(1, "FAILURE"));
        assertThat(jdbcClient
                .sql("""
                        SELECT status, attempt_count, last_error, sent_at, locked_by, locked_until
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query()
                .singleRow())
                .containsEntry("status", "PENDING")
                .containsEntry("attempt_count", 1)
                .containsEntry("last_error", reason)
                .containsEntry("sent_at", null)
                .containsEntry("locked_by", null)
                .containsEntry("locked_until", null);
        Instant savedTimestampForRetry = jdbcClient
                .sql("""
                        SELECT next_attempt_at
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
        assertThat(savedTimestampForRetry).isBetween(NOW.plusSeconds(45), NOW.plusSeconds(75));

        // when processBatch triggered once again
        deliveryWorker.processBatch();
        // no more messages provided
        verify(provider, times(1)).provide(any());

        // when processBatch triggered 3rd time, when Clock is after 'next_attempt_at'
        doReturn(savedTimestampForRetry).when(clock).instant();
        deliveryWorker.processBatch();
        // no more messages provided
        verify(provider, times(2)).provide(any());

        // then delivery is successfully sent
        assertThat(findAttempts(deliveryId)).containsExactly(
                new RecordedAttempt(1, "FAILURE"), new RecordedAttempt(2, "SUCCESS")
        );
        assertThat(jdbcClient
                .sql("""
                        SELECT status, attempt_count, last_error, sent_at
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query()
                .singleRow())
                .containsEntry("status", "SENT")
                .containsEntry("attempt_count", 2)
                .containsEntry("last_error", reason);
        Instant retrySentAt = jdbcClient
                .sql("""
                        SELECT sent_at
                        FROM delivery
                        WHERE id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query(OffsetDateTime.class)
                .single()
                .toInstant();
        assertThat(retrySentAt).isEqualTo(savedTimestampForRetry);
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
                        assertDoesNotThrow(() -> allowCommit.await(15, TimeUnit.SECONDS)));
                assertThat(released)
                        .as("Test allows the first transaction to commit after the second transaction claim")
                        .isTrue();
                return deliveries;
            }));

            try {
                assertThat(claimAcquired.await(5, TimeUnit.SECONDS)).isTrue();

                Future<List<ClaimedDelivery>> secondTask = executor.submit(deliveryService::claimNext);
                List<ClaimedDelivery> secondDeliveries = secondTask.get(5, TimeUnit.SECONDS);
                assertThat(secondDeliveries).isEmpty();
            } finally {
                allowCommit.countDown();
            }
            List<ClaimedDelivery> firstDeliveries = firstTask.get(5, TimeUnit.SECONDS);
            assertThat(firstDeliveries).hasSize(1);
        }
    }

    @Test
    void skipsDeliveryWithAnActiveLease() throws Exception {
        // given
        String location = createNotification();
        UUID deliveryId = findDeliveryId(location);
        assertThat(deliveryService.claimNext()).extracting(ClaimedDelivery::deliveryId).containsExactly(deliveryId);

        // when
        deliveryWorker.processBatch();

        // then
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveriesStatus.sending").value(1));
        assertThat(provider.hasProcessedForDeliveryId(deliveryId)).isFalse();
        assertThat(findAttempts(deliveryId)).isEmpty();
    }

    @Test
    void completesExpiredLeaseAfterProviderAlreadyAcceptedIt() throws Exception {
        // given
        String location = createNotification();
        UUID deliveryId = findDeliveryId(location);
        ClaimedDelivery originalClaim = deliveryService.claimNext().getFirst();
        NotificationMessage message = new NotificationMessage(
                deliveryId,
                originalClaim.ticker(),
                originalClaim.title(),
                originalClaim.sourceUrl(),
                originalClaim.recipient()
        );
        provider.provide(message);
        expireLease(deliveryId);

        // when
        deliveryWorker.processBatch();

        // then
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationStatus").value("COMPLETED"));
        assertThat(findAttempts(deliveryId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
        assertThat(provider.sentMessages())
                .filteredOn(sent -> sent.deliveryId().equals(deliveryId))
                .containsExactly(message);
    }

    @Test
    void ignoresCompletionFromPreviousClaimAfterDeliveryIsReclaimed() throws Exception {
        // given
        UUID deliveryId = findDeliveryId(createNotification());
        ClaimedDelivery originalClaim = deliveryService.claimNext().getFirst();
        expireLease(deliveryId);
        ClaimedDelivery newClaim = deliveryService.claimNext().getFirst();
        assertThat(newClaim.deliveryId()).isEqualTo(deliveryId);
        assertThat(newClaim.lockedBy()).isNotEqualTo(originalClaim.lockedBy());

        // when
        deliveryService.saveSuccessfulDelivery(originalClaim, NOW);

        // then
        assertThat(findAttempts(deliveryId)).isEmpty();
        deliveryService.saveSuccessfulDelivery(newClaim, NOW);
        assertThat(findAttempts(deliveryId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
    }

    @Test
    void completesRemainingDeliveriesAfterLostClaim() throws Exception {
        // given
        String firstLocation = createNotification();
        String secondLocation = createNotification();
        UUID firstId = findDeliveryId(firstLocation);
        UUID secondId = findDeliveryId(secondLocation);
        AtomicReference<UUID> lostClaimId = new AtomicReference<>();
        doAnswer(invocation -> {
            NotificationMessage message = invocation.getArgument(0);
            if (lostClaimId.compareAndSet(null, message.deliveryId())) {
                expireLease(message.deliveryId());
                assertThat(deliveryService.claimNext())
                        .extracting(ClaimedDelivery::deliveryId)
                        .containsExactly(message.deliveryId());
            }
            return invocation.callRealMethod();
        }).when(provider).provide(any(NotificationMessage.class));

        // when
        deliveryWorker.processBatch();

        // then
        UUID lostId = lostClaimId.get();
        assertThat(lostId).isIn(firstId, secondId);
        assertThat(findAttempts(lostId)).isEmpty();
        boolean firstClaimLost = firstId.equals(lostId);
        UUID remainingId = firstClaimLost ? secondId : firstId;
        String remainingLocation = firstClaimLost ? secondLocation : firstLocation;
        assertThat(findAttempts(remainingId)).containsExactly(new RecordedAttempt(1, "SUCCESS"));
        mockMvc.perform(get(remainingLocation))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationStatus").value("COMPLETED"));
    }

    @Test
    void markExpiredForExpireDelivery() throws Exception {
        // given
        String location = createNotification();
        UUID deliveryId = findDeliveryId(location);
        expireDelivery(deliveryId);

        // when
        deliveryWorker.markExpiredDeliveries();

        // then
        assertThat(jdbcClient
                .sql("SELECT id FROM delivery WHERE id = :deliveryId AND status = 'EXPIRED'")
                .param("deliveryId", deliveryId)
                .query(UUID.class)
                .optional()
        ).isPresent();
        assertThat(findAttempts(deliveryId)).isEmpty();
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationStatus").value("FAILED"));
        verifyNoInteractions(provider);
    }

    @Test
    void skipsProviderForExpireDelivery() throws Exception {
        // given
        String location = createNotification();
        UUID deliveryId = findDeliveryId(location);
        expireDelivery(deliveryId);

        // when
        deliveryWorker.processBatch();

        // then
        verifyNoInteractions(provider);
    }

    private void expireLease(UUID deliveryId) {
        jdbcClient
                .sql("UPDATE delivery SET locked_until = :expiredLeaseAt WHERE id = :deliveryId")
                .param("expiredLeaseAt", NOW.minusSeconds(1).atOffset(ZoneOffset.UTC))
                .param("deliveryId", deliveryId)
                .update();
    }

    private void expireDelivery(UUID deliveryId) {
        jdbcClient
                .sql("UPDATE delivery SET expires_at = :expiredAt WHERE id = :deliveryId")
                .param("expiredAt", NOW.minusSeconds(1).atOffset(ZoneOffset.UTC))
                .param("deliveryId", deliveryId)
                .update();
    }

    private List<RecordedAttempt> findAttempts(UUID deliveryId) {
        return jdbcClient
                .sql("""
                        SELECT attempt_number, outcome
                        FROM delivery_attempt
                        WHERE delivery_id = :deliveryId
                        """)
                .param("deliveryId", deliveryId)
                .query(RecordedAttempt.class)
                .list();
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
