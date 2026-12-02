package com.legatum.demo;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.UserRole;

@Service
public class DemoSessionService {

    private static final String PASSWORD_HASH = "$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC";
    private final JdbcTemplate jdbc;

    public DemoSessionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public DemoSession create() {
        var sessionId = UUID.randomUUID();
        var investorId = UUID.randomUUID();
        var beneficiaryId = UUID.randomUUID();
        var confirmerId = UUID.randomUUID();
        var confirmer2Id = UUID.randomUUID();
        var analystId = UUID.randomUUID();
        var operatorId = UUID.randomUUID();
        var sofiaId = UUID.randomUUID();
        var instituteId = UUID.randomUUID();

        jdbc.update("INSERT INTO demo_sessions (id, expires_at, simulated_at) VALUES (?, ?, NOW())",
                sessionId, OffsetDateTime.now().plusHours(24));
        insertUser(investorId, sessionId, "Carlos Almeida", "titular@legatum.demo", "BR", "INVESTOR", true);
        insertUser(beneficiaryId, sessionId, "Miguel Almeida", "beneficiario@legatum.demo", "BR", "BENEFICIARY", true);
        insertUser(confirmerId, sessionId, "Helena Costa", "confirmador@legatum.demo", "PT", "CONFIRMER", true);
        insertUser(confirmer2Id, sessionId, "André Vidal", "confirmador2@legatum.demo", "FR", "CONFIRMER", true);
        insertUser(analystId, sessionId, "Laura Nunes", "analista@legatum.demo", "BR", "ANALYST", true);
        insertUser(operatorId, sessionId, "Rafael Lima", "executor@legatum.demo", "BR", "OPERATOR", true);
        insertUser(sofiaId, sessionId, "Sofia Almeida", "sofia@legatum.demo", "PT", "BENEFICIARY", false);
        insertUser(instituteId, sessionId, "Instituto Horizonte", "instituto@legatum.demo", "BR", "BENEFICIARY", false);

        createFamily(sessionId, investorId, beneficiaryId, sofiaId, instituteId,
                "Família Almeida", "USD", "A", "ETF Global", "GLBL", "1000", "100");
        createFamily(sessionId, investorId, beneficiaryId, sofiaId, instituteId,
                "Família Moreau", "EUR", "B", "Fundo Europa", "EURO", "1800", "100");

        return new DemoSession(sessionId, "legatum-demo", List.of(
                new DemoAccount("titular@legatum.demo", "Carlos Almeida", UserRole.INVESTOR),
                new DemoAccount("beneficiario@legatum.demo", "Miguel Almeida", UserRole.BENEFICIARY),
                new DemoAccount("confirmador@legatum.demo", "Helena Costa", UserRole.CONFIRMER),
                new DemoAccount("analista@legatum.demo", "Laura Nunes", UserRole.ANALYST),
                new DemoAccount("executor@legatum.demo", "Rafael Lima", UserRole.OPERATOR)));
    }

    private void insertUser(UUID id, UUID sessionId, String name, String email, String country, String role, boolean active) {
        jdbc.update("""
                INSERT INTO users (id, session_id, full_name, email, country_code, role, active, password_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, sessionId, name, email, country, role, active, PASSWORD_HASH);
    }

    private void createFamily(UUID sessionId, UUID investorId, UUID beneficiaryId, UUID sofiaId, UUID instituteId,
            String name, String currency, String rule, String assetName, String symbol, String quantity, String price) {
        var portfolioId = UUID.randomUUID();
        var planId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO portfolios (id, session_id, investor_id, name, currency, jurisdiction_code)
                VALUES (?, ?, ?, ?, ?, ?)
                """, portfolioId, sessionId, investorId, name, currency, rule);
        jdbc.update("""
                INSERT INTO assets (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency)
                VALUES (?, ?, ?, ?, ?, ?::numeric, ?::numeric, ?)
                """, UUID.randomUUID(), sessionId, portfolioId, assetName, symbol, quantity, price, currency);
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, change_reason, effective_from)
                VALUES (?, ?, ?, 2, 'ACTIVE', ?, 'Cenário demonstrativo fictício', NOW())
                """, planId, sessionId, portfolioId, investorId);
        insertAllocation(sessionId, planId, beneficiaryId, "Filho", "40.0000");
        insertAllocation(sessionId, planId, sofiaId, "Filha", "35.0000");
        insertAllocation(sessionId, planId, instituteId, "Instituição", "25.0000");
    }

    private void insertAllocation(UUID sessionId, UUID planId, UUID beneficiaryId, String relationship, String percentage) {
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, ?, ?::numeric)
                """, UUID.randomUUID(), sessionId, planId, beneficiaryId, relationship, percentage);
    }

    public record DemoSession(UUID sessionId, String password, List<DemoAccount> accounts) {}
    public record DemoAccount(String email, String label, UserRole role) {}
}
