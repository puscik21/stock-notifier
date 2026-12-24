package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeliveryClaimService {

    private final DeliveryRepository deliveryRepository;

    @Transactional
    public Optional<UUID> claimNext() {
        return deliveryRepository.lockForWorker();
    }
}
