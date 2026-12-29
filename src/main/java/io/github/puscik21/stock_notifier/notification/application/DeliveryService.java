package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.DeliveryAttempt;
import io.github.puscik21.stock_notifier.notification.domain.DeliveryOutcome;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryAttemptRepository;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
    public void saveFailedDelivery(ClaimedDelivery delivery, Instant startedAt, String providerResponse) {
        UUID deliveryId = delivery.deliveryId();
        Instant sentAt = Instant.now(clock);
        int attemptNumber = delivery.attemptCount() + 1;
        if (!deliveryRepository.markDeliveryAsFailed(
                deliveryId, attemptNumber, delivery.lockedBy(), providerResponse)) {
            log.debug("Lost claim for delivery {}", deliveryId);
            return;
        }
        DeliveryAttempt deliveryFailure = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
                .attemptNumber(attemptNumber)
                .startedAt(startedAt)
                .finishedAt(sentAt)
                .outcome(DeliveryOutcome.FAILURE)
                .providerResponse(providerResponse)
                .build();
        deliveryAttemptRepository.addNewAttempt(deliveryFailure);
    }

    @Transactional
    public void saveFailedAttemptForRetry(ClaimedDelivery delivery, Instant startedAt, String providerResponse) {
        UUID deliveryId = delivery.deliveryId();
        Instant sentAt = Instant.now(clock);
        int attemptNumber = delivery.attemptCount() + 1;
        Instant nextAttemptAt = calculateBackOffForAttemptCount(sentAt, attemptNumber);
        if (!deliveryRepository.updateDeliveryAfterFailedAttempt(
                deliveryId, attemptNumber, delivery.lockedBy(), providerResponse, nextAttemptAt)) {
            log.debug("Lost claim for delivery {}", deliveryId);
            return;
        }
        DeliveryAttempt deliveryFailure = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
                .attemptNumber(attemptNumber)
                .startedAt(startedAt)
                .finishedAt(sentAt)
                .outcome(DeliveryOutcome.FAILURE)
                .providerResponse(providerResponse)
                .build();
        deliveryAttemptRepository.addNewAttempt(deliveryFailure);
    }

    private static Instant calculateBackOffForAttemptCount(Instant now, int count) {
        return switch (count) {
            case 1 -> now.plus(1, ChronoUnit.MINUTES);
            case 2 -> now.plus(5, ChronoUnit.MINUTES);
            case 3 -> now.plus(15, ChronoUnit.MINUTES);
            default -> now.plus(60, ChronoUnit.MINUTES);
        };
    }
}
