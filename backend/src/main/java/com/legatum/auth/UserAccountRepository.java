package com.legatum.auth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    @Query(value = """
            SELECT users.*
            FROM users
            JOIN demo_sessions ON demo_sessions.id = users.session_id
            WHERE users.session_id = :sessionId
              AND LOWER(users.email) = LOWER(:email)
              AND users.active = TRUE
              AND demo_sessions.expires_at > NOW()
            """, nativeQuery = true)
    Optional<UserAccount> findActiveAccount(
            @Param("sessionId") UUID sessionId,
            @Param("email") String email);
}
