package io.github.puscik21.stock_notifier.notification.application;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

@Validated
@ConfigurationProperties("notification")
public record NotificationProperties(@NotEmpty Set<@NotBlank @Email String> recipients) {
}
