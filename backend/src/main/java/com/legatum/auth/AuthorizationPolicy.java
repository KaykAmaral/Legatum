package com.legatum.auth;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class AuthorizationPolicy {

    public void requireSessionAndRole(
            AuthenticatedUser actor,
            UUID resourceSessionId,
            UserRole... allowedRoles) {
        requireActive(actor);
        if (!actor.sessionId().equals(resourceSessionId)) {
            throw denied();
        }
        if (Arrays.stream(allowedRoles).noneMatch(actor.role()::equals)) {
            throw denied();
        }
    }

    public void requireLinkedUser(AuthenticatedUser actor, UUID linkedUserId) {
        requireActive(actor);
        if (!actor.userId().equals(linkedUserId)) {
            throw denied();
        }
    }

    public void requireDifferentFromRequester(AuthenticatedUser actor, UUID requesterId) {
        requireActive(actor);
        if (actor.userId().equals(requesterId)) {
            throw denied();
        }
    }

    private void requireActive(AuthenticatedUser actor) {
        if (actor == null || !actor.active()) {
            throw denied();
        }
    }

    private AccessDeniedException denied() {
        return new AccessDeniedException("Acesso negado");
    }
}
