package com.legatum.demo;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
class DemoSessionMaintenance {
    private final JdbcTemplate jdbc;
    DemoSessionMaintenance(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    // Child records must be removed first. Shared jurisdiction rules are never visitor data.
    private static final List<String> VISITOR_TABLES=List.of(
            "demo_case_confirmations","demo_documents","demo_activity_history","demo_beneficiary_cases",
            "demo_family_beneficiaries","demo_custom_families","demo_workflows","audit_events","operations",
            "analyst_reviews","contestations","confirmations","evidences","notifications","case_assignments",
            "succession_cases","succession_events","plan_beneficiaries","succession_plans","assets","portfolios","users");

    @Scheduled(initialDelayString="PT5M",fixedDelayString="PT15M")
    @Transactional
    public void removeExpiredVisits() {
        var visits=jdbc.queryForList("""
                SELECT id FROM demo_sessions WHERE disposable AND expires_at<=NOW()
                ORDER BY expires_at LIMIT 50 FOR UPDATE SKIP LOCKED
                """,UUID.class);
        for(var session:visits) {
            for(String table:VISITOR_TABLES) jdbc.update("DELETE FROM "+table+" WHERE session_id=?",session);
            jdbc.update("DELETE FROM demo_sessions WHERE id=? AND disposable AND expires_at<=NOW()",session);
        }
    }
}
