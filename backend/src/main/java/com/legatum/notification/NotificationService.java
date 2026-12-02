package com.legatum.notification;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.shared.ResourceNotFoundException;

@Service
public class NotificationService {

    private final NotificationRepository repository;

    NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<NotificationView> findMine(AuthenticatedUser actor) {
        return repository.findByUser(actor.sessionId(), actor.userId());
    }

    @Transactional
    public NotificationView markRead(AuthenticatedUser actor, UUID notificationId) {
        if (repository.markRead(notificationId, actor.sessionId(), actor.userId()) != 1) {
            throw new ResourceNotFoundException();
        }
        return repository.findByUser(actor.sessionId(), actor.userId()).stream()
                .filter(notification -> notification.id().equals(notificationId))
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);
    }
}
