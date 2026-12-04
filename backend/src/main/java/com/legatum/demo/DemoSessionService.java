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
    private final DemoJurisdictionCatalog catalog;

    public DemoSessionService(JdbcTemplate jdbc,DemoJurisdictionCatalog catalog) {
        this.jdbc = jdbc;
        this.catalog=catalog;
    }

    @Transactional
    public DemoSession create() {
        var sessionId = UUID.randomUUID();
        var investorId = UUID.randomUUID();
        var beneficiaryId = UUID.randomUUID();
        var confirmerId = UUID.randomUUID();
        var confirmer2Id = UUID.randomUUID();
        var confirmer3Id = UUID.randomUUID();
        var analystId = UUID.randomUUID();
        var operatorId = UUID.randomUUID();
        var sofiaId = UUID.randomUUID();
        var instituteId = UUID.randomUUID();
        var julienId = UUID.randomUUID();
        var foundationId = UUID.randomUUID();
        var annaId = UUID.randomUUID();
        var jonasId = UUID.randomUUID();
        var miaId = UUID.randomUUID();
        var stiftungId = UUID.randomUUID();

        jdbc.update("INSERT INTO demo_sessions (id, expires_at, simulated_at, disposable) VALUES (?, ?, NOW(),TRUE)",
                sessionId, OffsetDateTime.now().plusHours(24));
        insertUser(investorId, sessionId, "Carlos Almeida", "titular@legatum.demo", "BR", "INVESTOR", true);
        insertUser(beneficiaryId, sessionId, "Miguel Almeida", "beneficiario@legatum.demo", "BR", "BENEFICIARY", true);
        insertUser(confirmerId, sessionId, "Helena Costa", "confirmador@legatum.demo", "PT", "CONFIRMER", true);
        insertUser(confirmer2Id, sessionId, "André Vidal", "confirmador2@legatum.demo", "FR", "CONFIRMER", true);
        insertUser(confirmer3Id, sessionId, "Clara Vogel", "confirmador3@legatum.demo", "DE", "CONFIRMER", true);
        insertUser(analystId, sessionId, "Laura Nunes", "analista@legatum.demo", "BR", "ANALYST", true);
        insertUser(operatorId, sessionId, "Rafael Lima", "executor@legatum.demo", "BR", "OPERATOR", true);
        insertUser(sofiaId, sessionId, "Sofia Almeida", "sofia@legatum.demo", "BR", "BENEFICIARY", true);
        insertUser(instituteId, sessionId, "Instituto Horizonte", "instituto@legatum.demo", "BR", "BENEFICIARY", true);
        insertUser(julienId, sessionId, "Julien Moreau", "julien@legatum.demo", "FR", "BENEFICIARY", true);
        insertUser(foundationId, sessionId, "Fondation Lumière", "lumiere@legatum.demo", "FR", "BENEFICIARY", true);
        insertUser(annaId, sessionId, "Anna Schneider", "anna@legatum.demo", "DE", "BENEFICIARY", true);
        insertUser(jonasId, sessionId, "Jonas Schneider", "jonas@legatum.demo", "DE", "BENEFICIARY", true);
        insertUser(miaId, sessionId, "Mia Schneider", "mia@legatum.demo", "DE", "BENEFICIARY", true);
        insertUser(stiftungId, sessionId, "Stiftung Morgen", "morgen@legatum.demo", "DE", "BENEFICIARY", true);

        var almeida = createFamily(sessionId, investorId, "Família Almeida", "USD", "A",
                "ETF Global", "GLBL", "1000", "100", List.of(
                        new AllocationSeed(beneficiaryId, "Filho", "40.0000"),
                        new AllocationSeed(sofiaId, "Filha", "35.0000"),
                        new AllocationSeed(instituteId, "Instituição", "25.0000")));
        var moreau = createFamily(sessionId, investorId, "Família Moreau", "EUR", "B",
                "Fundo Europa", "EURO", "1800", "100", List.of(
                        new AllocationSeed(julienId, "Filho", "60.0000"),
                        new AllocationSeed(foundationId, "Fundação", "40.0000")));
        var schneider = createFamily(sessionId, investorId, "Família Schneider", "EUR", "C",
                "Títulos Verdes", "GRUN", "3200", "100", List.of(
                        new AllocationSeed(annaId, "Filha", "30.0000"),
                        new AllocationSeed(jonasId, "Filho", "25.0000"),
                        new AllocationSeed(miaId, "Filha", "25.0000"),
                        new AllocationSeed(stiftungId, "Fundação", "20.0000")));
        insertWorkflow(sessionId, "almeida", almeida);
        insertWorkflow(sessionId, "moreau", moreau);
        insertWorkflow(sessionId, "schneider", schneider);

        return describe(sessionId);
    }

    @org.springframework.beans.factory.annotation.Value("${legatum.demo.max-new-sessions-per-hour:120}")
    private int hourlyLimit;

    @Transactional
    public DemoSession open(UUID previous) {
        if(previous!=null && !previous.equals(new UUID(0,1)) && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM demo_sessions WHERE id=? AND expires_at>NOW())",Boolean.class,previous)))
            return describe(previous);
        jdbc.execute("SELECT pg_advisory_xact_lock(19760418)");
        int recent=jdbc.queryForObject("SELECT count(*) FROM demo_sessions WHERE created_at>NOW()-INTERVAL '1 hour'",Integer.class);
        if(recent>=hourlyLimit) throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"Limite temporário de novas demonstrações");
        return create();
    }

    private DemoSession describe(UUID session) {
        var staff=jdbc.query("""
                SELECT email,full_name,role FROM users WHERE session_id=? AND active AND role<>'BENEFICIARY'
                ORDER BY role,email
                """,(rs,n)->new DemoAccount(rs.getString(1),rs.getString(2),UserRole.valueOf(rs.getString(3))),session);
        var families=jdbc.query("""
                SELECT w.family_id,p.name,cf.investor_name,cf.bank_name,
                    COALESCE(cf.country_code,p.structure_country_code),m.country_name,p.jurisdiction_code,p.currency
                FROM demo_workflows w JOIN portfolios p ON p.id=w.portfolio_id LEFT JOIN demo_custom_families cf
                    ON cf.session_id=w.session_id AND cf.family_id=w.family_id
                JOIN demo_country_jurisdictions m ON m.country_code=COALESCE(cf.country_code,p.structure_country_code)
                WHERE w.session_id=? ORDER BY p.name,w.family_id
                """,(rs,n)->new CustomDemoFamilyService.Family(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),
                    rs.getString(6),rs.getString(7).trim(),rs.getString(8).trim(),
                    CustomDemoFamilyService.beneficiaries(jdbc,session,rs.getString(1))),session);
        return new DemoSession(session,"legatum-demo",staff,families,catalog.available());
    }

    private void insertUser(UUID id, UUID sessionId, String name, String email, String country, String role, boolean active) {
        jdbc.update("""
                INSERT INTO users (id, session_id, full_name, email, country_code, date_of_birth, role, active, password_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, sessionId, name, email, country,
                "BENEFICIARY".equals(role)?java.time.LocalDate.of(1990,1,1):null,
                role, active, PASSWORD_HASH);
    }

    private UUID createFamily(UUID sessionId, UUID investorId, String name, String currency, String rule,
            String assetName, String symbol, String quantity, String price, List<AllocationSeed> allocations) {
        var portfolioId = UUID.randomUUID();
        var planId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO portfolios (id, session_id, investor_id, name, currency, jurisdiction_code,structure_country_code)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, portfolioId, sessionId, investorId, name, currency, rule,
                switch(rule) { case "A" -> "BR"; case "B" -> "FR"; default -> "DE"; });
        jdbc.update("""
                INSERT INTO assets (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency)
                VALUES (?, ?, ?, ?, ?, ?::numeric, ?::numeric, ?)
                """, UUID.randomUUID(), sessionId, portfolioId, assetName, symbol, quantity, price, currency);
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, change_reason, effective_from)
                VALUES (?, ?, ?, 2, 'ACTIVE', ?, 'Cenário demonstrativo fictício', NOW())
                """, planId, sessionId, portfolioId, investorId);
        allocations.forEach(allocation -> insertAllocation(sessionId, planId, allocation.beneficiaryId(),
                allocation.relationship(), allocation.percentage()));
        return portfolioId;
    }

    private void insertWorkflow(UUID sessionId, String familyId, UUID portfolioId) {
        jdbc.update("INSERT INTO demo_workflows (session_id, family_id, portfolio_id) VALUES (?, ?, ?)",
                sessionId, familyId, portfolioId);
    }

    private void insertAllocation(UUID sessionId, UUID planId, UUID beneficiaryId, String relationship, String percentage) {
        jdbc.update("""
                INSERT INTO plan_beneficiaries
                    (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                VALUES (?, ?, ?, ?, ?, ?::numeric)
                """, UUID.randomUUID(), sessionId, planId, beneficiaryId, relationship, percentage);
    }

    public record DemoSession(UUID sessionId, String password, List<DemoAccount> accounts,
            List<CustomDemoFamilyService.Family> families,List<DemoJurisdictionCatalog.Country> jurisdictions) {}
    public record DemoAccount(String email, String label, UserRole role) {}
    private record AllocationSeed(UUID beneficiaryId, String relationship, String percentage) {}
}
