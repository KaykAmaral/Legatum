package com.legatum.notification;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationView(
        UUID id,
        UUID caseId,
        String title,
        String message,
        String type,
        OffsetDateTime readAt,
        OffsetDateTime createdAt) {
}
