package io.github.puscik21.stock_notifier.notification.application;

import io.github.puscik21.stock_notifier.notification.persistence.ClaimedDelivery;
import io.github.puscik21.stock_notifier.notification.persistence.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeliveryClaimService {

    private final DeliveryRepository deliveryRepository;

    @Transactional
    public List<ClaimedDelivery> claimNext() {
        return deliveryRepository.lockForWorker();
    }
}
