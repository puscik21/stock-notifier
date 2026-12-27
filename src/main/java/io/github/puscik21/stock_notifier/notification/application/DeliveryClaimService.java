package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.DeliveryAttempt;
import io.github.puscik21.stock_notifier.notification.domain.DeliveryOutcome;
import io.github.puscik21.stock_notifier.notification.domain.delivery.DeliveryStatus;
import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryAttemptRepository;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryFailureUpdate;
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
public class DeliveryClaimService { // TODO: rethink name

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final Clock clock;

    @Transactional
    public List<ClaimedDelivery> claimNext() {
        return deliveryRepository.lockForWorker();
    }

    @Transactional
    public void saveSuccessfulDelivery(ClaimedDelivery delivery, Instant startedAt) {
        UUID deliveryId = delivery.deliveryId();
        log.info("SUCCESS for: {}", deliveryId); // TODO: remove after tests or improve
        int attemptNumber = delivery.attemptCount() + 1;
        DeliveryAttempt deliverySuccess = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
                .attemptNumber(attemptNumber)
                .startedAt(startedAt)
                .finishedAt(Instant.now(clock))
                .outcome(DeliveryOutcome.SUCCESS)
                .build();
        deliveryRepository.markDeliveryAsSent(deliveryId, attemptNumber, delivery.lockedBy());
        deliveryAttemptRepository.addNewAttempt(deliverySuccess);
    }

    @Transactional
    public void saveFailedDelivery(ClaimedDelivery delivery, Instant startedAt, String providerResponse) {
        UUID deliveryId = delivery.deliveryId();
        log.info("FAILED for: {}", deliveryId); // TODO: remove after tests or improve - possibly warning log
        int attemptNumber = delivery.attemptCount() + 1;
        Instant sentAt = Instant.now(clock);
        // TODO: think about better update of 'next_attempt_at': Backoff + Jitter
        Instant nextAttemptAt = sentAt.plusSeconds(60L * delivery.attemptCount());
        DeliveryFailureUpdate.DeliveryFailureUpdateBuilder deliveryFailureUpdateBuilder = DeliveryFailureUpdate
                .builder()
                .deliveryId(deliveryId)
                .attemptCount(attemptNumber)
                .lockedBy(delivery.lockedBy())
                .lastError(providerResponse)
                .sentAt(sentAt)
                .nextAttemptAt(nextAttemptAt);
        if (attemptNumber >= delivery.maxAttempts()) {
            deliveryFailureUpdateBuilder.status(DeliveryStatus.FAILED);
        } else {
            deliveryFailureUpdateBuilder.status(DeliveryStatus.SENDING);
        }
        deliveryRepository.updateDeliveryAfterFailure(deliveryFailureUpdateBuilder.build());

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
}
