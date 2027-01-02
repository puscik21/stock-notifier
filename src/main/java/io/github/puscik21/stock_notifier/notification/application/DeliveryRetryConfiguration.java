package io.github.puscik21.stock_notifier.notification.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Random;

@Configuration(proxyBeanMethods = false)
class DeliveryRetryConfiguration {

    @Bean
    Random deliveryRetryRandom() {
        return new Random();
    }
}
