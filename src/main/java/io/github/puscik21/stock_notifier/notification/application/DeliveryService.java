package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.DeliveryAttempt;
import io.github.puscik21.stock_notifier.notification.domain.DeliveryOutcome;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryAttemptRepository;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final Clock clock;

    @Transactional
    public List<ClaimedDelivery> claimNext() {
        return deliveryRepository.lockForWorker();
    }

    // TODO: think about refactor - DRYing these methods
    @Transactional
    public void saveSuccessfulDelivery(ClaimedDelivery delivery, Instant startedAt) {
        UUID deliveryId = delivery.deliveryId();
        Instant sentAt = Instant.now(clock);
        int attemptNumber = delivery.attemptCount() + 1;
        if (!deliveryRepository.markDeliveryAsSent(deliveryId, attemptNumber, delivery.lockedBy(), sentAt)) {
            log.debug("Lost claim for delivery {}", deliveryId);
            return;
        }
        DeliveryAttempt deliverySuccess = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
                .attemptNumber(attemptNumber)
                .startedAt(startedAt)
                .finishedAt(sentAt)
                .outcome(DeliveryOutcome.SUCCESS)
                .build();
        deliveryAttemptRepository.addNewAttempt(deliverySuccess);
    }

    @Transactional
    public boolean saveTerminalFailure(
                                       ClaimedDelivery delivery, Instant startedAt, String providerResponse, DeliveryStatus status
    ) {
        UUID deliveryId = delivery.deliveryId();
        int attemptNumber = delivery.attemptCount() + 1;
        if (!deliveryRepository.markDeliveryAfterTerminalFailure(
                deliveryId, attemptNumber, delivery.lockedBy(), providerResponse, status)) {
            log.debug("Lost claim for delivery {}", deliveryId);
            return false;
        }
        insertFailedAttempt(deliveryId, attemptNumber, startedAt, providerResponse);
        return true;
    }

    @Transactional
    public boolean saveFailedAttemptForRetry(
                                             ClaimedDelivery delivery, Instant startedAt, String providerResponse, Instant nextAttemptAt
    ) {
        UUID deliveryId = delivery.deliveryId();
        int attemptNumber = delivery.attemptCount() + 1;
        if (!deliveryRepository.updateDeliveryAfterFailedAttempt(
                deliveryId, attemptNumber, delivery.lockedBy(), providerResponse, nextAttemptAt)) {
            log.debug("Lost claim for delivery {}", deliveryId);
            return false;
        }
        insertFailedAttempt(deliveryId, attemptNumber, startedAt, providerResponse);
        return true;
    }

    private void insertFailedAttempt(UUID deliveryId, int attemptNumber, Instant startedAt, String providerResponse) {
        DeliveryAttempt deliveryFailure = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
                .attemptNumber(attemptNumber)
                .startedAt(startedAt)
                .finishedAt(Instant.now(clock))
                .outcome(DeliveryOutcome.FAILURE)
                .providerResponse(providerResponse)
                .build();
        deliveryAttemptRepository.addNewAttempt(deliveryFailure);
    }

    public void markExpired() {
        int numberOfExpired = deliveryRepository.markExpired();
        if (numberOfExpired > 0) {
            log.info("Marked {} deliveries as expired", numberOfExpired);
        }
    }
}
