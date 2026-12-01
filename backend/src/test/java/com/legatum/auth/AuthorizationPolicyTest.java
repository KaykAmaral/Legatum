package com.legatum.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class AuthorizationPolicyTest {

    private final AuthorizationPolicy policy = new AuthorizationPolicy();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final AuthenticatedUser confirmer = user(actorId, sessionId, UserRole.CONFIRMER);

    @Test
    void allowsExpectedRoleInsideTheSameSession() {
        assertThatCode(() -> policy.requireSessionAndRole(confirmer, sessionId, UserRole.CONFIRMER))
                .doesNotThrowAnyException();
    }

    @Test
    void deniesUnexpectedRole() {
        assertThatThrownBy(() -> policy.requireSessionAndRole(confirmer, sessionId, UserRole.OPERATOR))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void deniesAccessBetweenSessions() {
        assertThatThrownBy(() -> policy.requireSessionAndRole(
                confirmer,
                UUID.randomUUID(),
                UserRole.CONFIRMER))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void deniesRequesterConfirmingOrExecutingOwnOperation() {
        assertThatThrownBy(() -> policy.requireDifferentFromRequester(confirmer, actorId))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void allowsAnIndependentActor() {
        assertThatCode(() -> policy.requireDifferentFromRequester(confirmer, UUID.randomUUID()))
                .doesNotThrowAnyException();
    }

    @Test
    void deniesAccessWithoutTheRequiredLink() {
        assertThatThrownBy(() -> policy.requireLinkedUser(confirmer, UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    private AuthenticatedUser user(UUID userId, UUID userSessionId, UserRole role) {
        return new AuthenticatedUser(
                userId,
                userSessionId,
                "Usuário de teste",
                "teste@legatum.demo",
                "hash",
                role,
                true);
    }
}
