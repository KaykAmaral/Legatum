package com.legatum.notification;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {

    private final JdbcTemplate jdbc;

    public NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID sessionId, UUID userId, UUID caseId) {
        jdbc.update("""
                INSERT INTO notifications
                    (id, session_id, user_id, case_id, title, message, type)
                VALUES (?, ?, ?, ?, 'Novo processo sucessório',
                        'Você possui um novo processo sucessório disponível para acompanhamento.',
                        'SUCCESSION_CASE_CREATED')
                """, id, sessionId, userId, caseId);
    }

    public List<NotificationView> findByUser(UUID sessionId, UUID userId) {
        return jdbc.query("""
                SELECT id, case_id, title, message, type, read_at, created_at
                FROM notifications
                WHERE session_id = ? AND user_id = ?
                ORDER BY created_at DESC, id DESC
                """, (result, rowNumber) -> new NotificationView(
                        result.getObject("id", UUID.class),
                        result.getObject("case_id", UUID.class),
                        result.getString("title"),
                        result.getString("message"),
                        result.getString("type"),
                        result.getObject("read_at", java.time.OffsetDateTime.class),
                        result.getObject("created_at", java.time.OffsetDateTime.class)), sessionId, userId);
    }

    public int markRead(UUID id, UUID sessionId, UUID userId) {
        return jdbc.update("""
                UPDATE notifications
                SET read_at = COALESCE(read_at, NOW())
                WHERE id = ? AND session_id = ? AND user_id = ?
                """, id, sessionId, userId);
    }
}
