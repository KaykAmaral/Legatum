package com.legatum.notification;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.legatum.auth.AuthenticatedUser;

@RestController
@RequestMapping("/api/notifications")
class NotificationController {

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    List<NotificationView> findMine(@AuthenticationPrincipal AuthenticatedUser actor) {
        return notifications.findMine(actor);
    }

    @PostMapping("/{notificationId}/read")
    NotificationView markRead(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID notificationId) {
        return notifications.markRead(actor, notificationId);
    }
}
