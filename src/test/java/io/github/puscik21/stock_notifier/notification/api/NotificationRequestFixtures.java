package io.github.puscik21.stock_notifier.notification.api;

import java.util.UUID;

final class NotificationRequestFixtures {

    private NotificationRequestFixtures() {
    }

    static String aNotificationRequest(UUID idempotencyKey, String title) {
        return """
                {
                  "idempotencyKey": "%s",
                  "ticker": "NVDA",
                  "title": "%s",
                  "sourceUrl": "https://example.com/nvidia/results",
                  "discoveredAt": "2026-12-19T10:00:00Z"
                }
                """.formatted(idempotencyKey, title);
    }
}
