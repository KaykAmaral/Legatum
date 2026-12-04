package com.legatum.demo;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;

@Service
class CustomDemoFamilyService {
    private final JdbcTemplate jdbc;
    private final AuthorizationPolicy authorization;
    private final DemoJurisdictionCatalog catalog;
    CustomDemoFamilyService(JdbcTemplate jdbc, AuthorizationPolicy authorization,DemoJurisdictionCatalog catalog) {
        this.jdbc = jdbc; this.authorization = authorization; this.catalog=catalog;
    }

    @Transactional
    Family create(AuthenticatedUser actor, CustomDemoFamilyController.CreateFamily request) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.INVESTOR);
        var sum = request.beneficiaries().stream().map(CustomDemoFamilyController.Beneficiary::percentage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(new BigDecimal("100")) != 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A distribuição deve somar 100%");
        if (request.beneficiaries().stream().map(b -> b.name().trim().toLowerCase(java.util.Locale.ROOT)).distinct().count() != request.beneficiaries().size())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Os nomes dos beneficiários devem ser diferentes");
        if (request.beneficiaries().stream().anyMatch(b -> b.dateOfBirth() == null))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe a data de nascimento de cada beneficiário");
        var session = actor.sessionId();
        var familyId = "custom-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        var portfolio = UUID.randomUUID();
        var plan = UUID.randomUUID();
        var jurisdiction=catalog.require(request.countryCode());
        var country=jurisdiction.code();
        var rule=jurisdiction.ruleCode();
        var currency=jurisdiction.currency();
        for(var beneficiary:request.beneficiaries()) catalog.require(beneficiary.countryCode()==null?country:beneficiary.countryCode());
        jdbc.update("INSERT INTO portfolios (id, session_id, investor_id, name, currency, jurisdiction_code, structure_country_code) VALUES (?, ?, ?, ?, ?, ?, ?)",
                portfolio, session, actor.userId(), request.name().trim(), currency, rule,country);
        jdbc.update("INSERT INTO assets (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency) VALUES (?, ?, ?, ?, ?, 1, ?, ?)",
                UUID.randomUUID(), session, portfolio, "Investimento inicial", "INICIAL", request.initialAmount(), currency);
        jdbc.update("INSERT INTO succession_plans (id, session_id, portfolio_id, version, status, created_by, change_reason, effective_from) VALUES (?, ?, ?, 1, 'ACTIVE', ?, 'Plano demonstrativo', NOW())",
                plan, session, portfolio, actor.userId());
        jdbc.update("INSERT INTO demo_workflows (session_id, family_id, portfolio_id, stage) VALUES (?, ?, ?, 1)", session, familyId, portfolio);
        jdbc.update("INSERT INTO demo_custom_families (session_id, family_id, name, investor_name, bank_name, country_code) VALUES (?, ?, ?, ?, ?, ?)",
                session, familyId, request.name().trim(), request.investorName().trim(), request.bankName().trim(), country);
        for (var b : request.beneficiaries()) {
            var id = UUID.randomUUID();
            jdbc.update("INSERT INTO users (id, session_id, full_name, email, country_code, date_of_birth, role, active, password_hash) SELECT ?, ?, ?, ?, ?, ?, 'BENEFICIARY', TRUE, password_hash FROM users WHERE id = ? AND session_id = ?",
                    id, session, b.name().trim(), "demo-" + id + "@legatum.demo", b.countryCode()==null?country:b.countryCode(), b.dateOfBirth(), actor.userId(), session);
            jdbc.update("INSERT INTO plan_beneficiaries (id, session_id, plan_id, beneficiary_id, relationship, percentage) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), session, plan, id, b.relationship().trim(), b.percentage());
            jdbc.update("INSERT INTO demo_family_beneficiaries (session_id, family_id, beneficiary_id) VALUES (?, ?, ?)", session, familyId, id);
        }
        return list(actor).stream().filter(f -> f.id().equals(familyId)).findFirst().orElseThrow();
    }

    @Transactional(readOnly = true)
    List<Family> list(AuthenticatedUser actor) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.INVESTOR);
        return jdbc.query("""
                SELECT f.family_id,f.name,f.investor_name,f.bank_name,f.country_code,m.country_name,m.rule_code,m.currency
                FROM demo_custom_families f JOIN demo_country_jurisdictions m ON m.country_code=f.country_code
                WHERE f.session_id=? ORDER BY f.name,f.family_id
                """,
                (rs, n) -> new Family(rs.getString("family_id"), rs.getString("name"), rs.getString("investor_name"),
                        rs.getString("bank_name"), rs.getString("country_code"),rs.getString("country_name"),
                        rs.getString("rule_code").trim(),rs.getString("currency").trim(),beneficiaries(jdbc,actor.sessionId(), rs.getString("family_id"))), actor.sessionId());
    }

    static List<Beneficiary> beneficiaries(JdbcTemplate jdbc,UUID session, String familyId) {
        return jdbc.query("""
                SELECT u.id, u.full_name, u.email, pb.relationship, pb.percentage,u.country_code
                FROM demo_workflows w JOIN succession_plans sp ON sp.portfolio_id=w.portfolio_id AND sp.status='ACTIVE'
                JOIN plan_beneficiaries pb ON pb.plan_id=sp.id JOIN users u ON u.id=pb.beneficiary_id
                WHERE w.session_id=? AND w.family_id=? ORDER BY pb.percentage DESC,u.full_name,u.id
                """, (rs, n) -> new Beneficiary(rs.getObject("id", UUID.class), rs.getString("full_name"), rs.getString("email"),
                        rs.getString("relationship"), rs.getBigDecimal("percentage"),rs.getString("country_code").trim()), session, familyId);
    }
    record Beneficiary(UUID id, String name, String email, String relationship, BigDecimal percentage,String countryCode) {}
    record Family(String id, String name, String investorName, String bankName, String countryCode,
            String countryName,String ruleCode,String currency,List<Beneficiary> beneficiaries) {}
}
