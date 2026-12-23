package io.github.puscik21.stock_notifier.notification.api;

import io.github.puscik21.stock_notifier.notification.application.CreateNewsEventCommand;
import io.github.puscik21.stock_notifier.notification.application.NotificationService;
import io.github.puscik21.stock_notifier.notification.application.NotificationState;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService service;

    @PostMapping("/notifications")
    public ResponseEntity<Void> postNotification(@RequestBody @Valid CreateNotificationRequest request) {
        log.info("Received: " + request);
        CreateNewsEventCommand createNewsEventCommand = toCommand(request);
        UUID eventId = service.acceptNotification(createNewsEventCommand);
        return ResponseEntity
                .accepted()
                .location(URI.create("/api/v1/notifications/" + eventId))
                .build();
    }

    @GetMapping("/notifications/{id}")
    public ResponseEntity<NotificationStateResponse> getNotification(@PathVariable UUID id) {
        log.info("Received GET for notification with id: {}", id);
        NotificationState state = service.getNotificationState(id);
        return ResponseEntity
                .ok(
                        new NotificationStateResponse(state.event(), state.deliveriesStatus(), state.status().name()));
    }

    private CreateNewsEventCommand toCommand(CreateNotificationRequest request) {
        return new CreateNewsEventCommand(
                request.idempotencyKey(),
                request.ticker(),
                request.title(),
                request.sourceUrl(),
                request.discoveredAt()
        );
    }
}
