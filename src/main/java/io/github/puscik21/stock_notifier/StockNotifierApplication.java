package io.github.puscik21.stock_notifier;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class StockNotifierApplication {

    public static void main(String[] args) {
        SpringApplication.run(StockNotifierApplication.class, args);
    }
}
