package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.domain.DeliveryAttempt;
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
public class DeliveryClaimService { // TODO: rethink name

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final Clock clock;

    @Transactional
    public List<ClaimedDelivery> claimNext() {
        return deliveryRepository.lockForWorker();
    }

    @Transactional
    public void saveSuccessfulDelivery(UUID deliveryId, Instant startedAt) {
        log.info("SUCCESS for: {}", deliveryId); // TODO: remove after tests or improve
        DeliveryAttempt deliverySuccess = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
//                                .attemptNumber() TODO: rethink approach
                .startedAt(startedAt)
                .finishedAt(Instant.now(clock))
                .build();
        deliveryAttemptRepository.addNewAttempt(deliverySuccess);
        deliveryRepository.markDeliveryAsSent(deliveryId);
    }

    @Transactional
    public void saveFailedDelivery(UUID deliveryId, Instant startedAt, String providerResponse) {
        log.info("FAILED for: {}", deliveryId); // TODO: remove after tests or improve - possibly warning log
        DeliveryAttempt deliveryFailure = DeliveryAttempt.builder()
                .deliveryId(deliveryId)
//                                .attemptNumber() TODO: rethink approach, can I use some SQL increment method?
                .startedAt(startedAt)
                .finishedAt(Instant.now(clock))
//                .outcome() // TODO: for what was 'outcome'? xd
                .providerResponse(providerResponse)
                .build();
        deliveryAttemptRepository.addNewAttempt(deliveryFailure);
        deliveryRepository.markDeliveryAsSent(deliveryId);
    }
}
