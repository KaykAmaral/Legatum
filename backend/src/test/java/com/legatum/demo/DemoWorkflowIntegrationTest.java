package com.legatum.demo;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.when;
import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.UserRole;

@SpringBootTest
@Transactional
class DemoWorkflowIntegrationTest {
    @Autowired DemoSessionService sessions;
    @Autowired DemoWorkflowService workflows;
    @Autowired CustomDemoFamilyService customFamilies;
    @Autowired JdbcTemplate jdbc;
    @Autowired DemoSessionMaintenance maintenance;
    @Autowired com.legatum.audit.AuditService audit;
    @MockitoBean D9GatewayClient d9;

    private AuthenticatedUser actor(UUID session, String email, UserRole role) {
        UUID id = jdbc.queryForObject("SELECT id FROM users WHERE session_id = ? AND email = ?", UUID.class, session, email);
        return new AuthenticatedUser(id, session, email, email, "", role, true);
    }

    @Test void customFamilyUsesSelectedBeneficiaryAndSessionIsolation() {
        var session = sessions.create().sessionId();
        var investor = actor(session, "titular@legatum.demo", UserRole.INVESTOR);
        var family = customFamilies.create(investor, new CustomDemoFamilyController.CreateFamily(
                "Família Teste", "Investidor Teste", "Banco Fictício", "FR", new BigDecimal("1000.00"),
                java.util.List.of(new CustomDemoFamilyController.Beneficiary("Pessoa A", "Filha", new BigDecimal("30"),"BR",java.time.LocalDate.of(1990,1,1)),
                        new CustomDemoFamilyController.Beneficiary("Pessoa B", "Filho", new BigDecimal("70"),"BR",java.time.LocalDate.of(1990,1,1)))));
        var first = actor(session, family.beneficiaries().get(0).email(), UserRole.BENEFICIARY);
        var second = actor(session, family.beneficiaries().get(1).email(), UserRole.BENEFICIARY);
        assertEquals(0, workflows.state(first, family.id()).beneficiaryAvailable().compareTo(family.beneficiaries().get(0).percentage().multiply(BigDecimal.TEN)));
        assertEquals(0, workflows.state(second, family.id()).beneficiaryAvailable().compareTo(family.beneficiaries().get(1).percentage().multiply(BigDecimal.TEN)));
        var otherSession = sessions.create().sessionId();
        var outsider = actor(otherSession, "beneficiario@legatum.demo", UserRole.BENEFICIARY);
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> workflows.state(outsider, family.id()));
    }

    @Test void crossBorderMinorUsesStricterRequirementsAndCannotRequest() {
        var session=sessions.create().sessionId();
        var investor=actor(session,"titular@legatum.demo",UserRole.INVESTOR);
        var family=customFamilies.create(investor,new CustomDemoFamilyController.CreateFamily(
                "Família Transfronteiriça","Investidor","Banco Fictício","BR",new BigDecimal("1000"),
                java.util.List.of(new CustomDemoFamilyController.Beneficiary("Pessoa Menor","Filha",
                        new BigDecimal("100"),"FR",java.time.LocalDate.of(2015,1,1)))));
        var person=actor(session,family.beneficiaries().getFirst().email(),UserRole.BENEFICIARY);
        var state=workflows.state(person,family.id());
        assertEquals(5,state.requiredDocuments().size());
        assertEquals(72,state.conditions().contestHours());
        assertEquals(21,state.conditions().majorityAge());
        assertEquals("BR",state.conditions().structureCountry());
        assertEquals("FR",state.conditions().beneficiaryCountry());
        assertEquals("FR",state.allocations().getFirst().countryCode());
        assertTrue(state.rule().explanation().contains("BR (regra A v1) e FR (regra B v1)"));
        assertEquals(1,state.rule().beneficiaryVersion());
        assertTrue(state.conditions().requiresReview());
        assertEquals(0,new BigDecimal("10").compareTo(state.redemptionRate()));
        assertFalse(state.conditions().adult());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.requestOperation(person,family.id(),
                new DemoWorkflowController.OperationRequest("REDEMPTION",BigDecimal.ONE,null)));
    }
    @Test void newerRuleAppliesOnlyToNewCases() {
        var session=sessions.create().sessionId();
        var investor=actor(session,"titular@legatum.demo",UserRole.INVESTOR);
        var old=workflows.state(investor,"moreau");
        assertEquals(3,old.requiredDocuments().size());
        assertEquals(1,old.rule().beneficiaryVersion());
        jdbc.update("""
            INSERT INTO jurisdiction_rules(code,version,name,required_confirmations,requires_analyst_review,
                contest_period_hours,redemption_penalty,configuration,effective_from)
            VALUES ('B',2,'Regra fictícia B v2',3,true,120,12,
                '{"majorityAge":22,"requiredDocumentCount":4,"requiresFiscalOpinion":true}'::jsonb,NOW()-INTERVAL '1 minute')
            """);
        var family=customFamilies.create(investor,new CustomDemoFamilyController.CreateFamily(
                "Família Versão 2","Investidor","Banco Fictício","FR",new BigDecimal("1000"),
                java.util.List.of(new CustomDemoFamilyController.Beneficiary("Beneficiária","Filha",
                        new BigDecimal("100"),"FR",java.time.LocalDate.of(1990,1,1)))));
        var next=workflows.state(investor,family.id());
        assertEquals(4,next.requiredDocuments().size());
        assertEquals(3,next.conditions().requiredConfirmations());
        assertEquals(120,next.conditions().contestHours());
        assertEquals(22,next.conditions().majorityAge());
        assertTrue(next.conditions().requiresFiscal());
        assertEquals(2,next.rule().structureVersion());
        assertEquals(2,next.rule().beneficiaryVersion());
        assertEquals(3,workflows.state(investor,"moreau").requiredDocuments().size());
        assertEquals(1,workflows.state(investor,"moreau").rule().beneficiaryVersion());
    }

    @Test void newCountryCanBeConfiguredWithoutBusinessCode() {
        var session=sessions.create().sessionId();
        var investor=actor(session,"titular@legatum.demo",UserRole.INVESTOR);
        jdbc.update("""
            INSERT INTO jurisdiction_rules(code,version,name,required_confirmations,requires_analyst_review,
                contest_period_hours,redemption_penalty,configuration,effective_from)
            VALUES ('D',1,'Regra fictícia de teste',2,false,60,7,
                '{"majorityAge":20,"requiredDocumentCount":4,"requiresFiscalOpinion":false}'::jsonb,NOW()-INTERVAL '1 minute')
            """);
        jdbc.update("INSERT INTO demo_country_jurisdictions(country_code,country_name,currency,rule_code) VALUES ('ES','País fictício de teste','EUR','D')");
        var family=customFamilies.create(investor,new CustomDemoFamilyController.CreateFamily(
                "Família Nova","Investidor","Banco Fictício","ES",new BigDecimal("1000"),
                java.util.List.of(new CustomDemoFamilyController.Beneficiary("Beneficiária","Filha",
                        new BigDecimal("100"),"ES",java.time.LocalDate.of(1990,1,1)))));
        var state=workflows.state(investor,family.id());
        assertEquals(4,state.requiredDocuments().size());
        assertEquals("ES",state.conditions().structureCountry());
        assertEquals("ES",state.conditions().beneficiaryCountry());
        assertEquals("D",state.rule().structureCode());
        assertEquals(60,state.conditions().contestHours());
        assertEquals(20,state.conditions().majorityAge());
        assertEquals("EUR",family.currency());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->customFamilies.create(investor,
                new CustomDemoFamilyController.CreateFamily("Família Inválida","Investidor","Banco Fictício","ZZ",
                    new BigDecimal("1000"),java.util.List.of(new CustomDemoFamilyController.Beneficiary(
                    "Pessoa","Filha",new BigDecimal("100"),"ZZ",java.time.LocalDate.of(1990,1,1))))));
    }
    @Test void jurisdictionCountsAndBeneficiaryEdits() {
        var session = sessions.create().sessionId();
        var investor = actor(session, "titular@legatum.demo", UserRole.INVESTOR);
        assertEquals(5, workflows.state(investor, "almeida").requiredDocuments().size());
        assertEquals(3, workflows.state(investor, "moreau").requiredDocuments().size());
        assertEquals(2, workflows.state(investor, "schneider").requiredDocuments().size());
        var result = workflows.updateAllocations(investor, "almeida", new DemoWorkflowController.AllocationRequest(java.util.List.of(
                new DemoWorkflowController.AllocationItem("Miguel Almeida", "Filho", new BigDecimal("60")),
                new DemoWorkflowController.AllocationItem("Novo Beneficiário", "Familiar", new BigDecimal("40"),"BR",java.time.LocalDate.of(1990,1,1)))));
        assertEquals(2, result.allocations().size());
        assertTrue(result.allocations().stream().anyMatch(a -> a.name().equals("Novo Beneficiário") && a.email() != null));
        assertTrue(result.allocations().stream().noneMatch(a -> a.name().equals("Sofia Almeida")));
    }

    @Test void eventNoticeContactAndHumanHoldArePersistedAndAuthorized() {
        var session=sessions.create().sessionId();
        var family="almeida";
        var investor=actor(session,"titular@legatum.demo",UserRole.INVESTOR);
        var analyst=actor(session,"analista@legatum.demo",UserRole.ANALYST);
        var miguel=actor(session,"beneficiario@legatum.demo",UserRole.BENEFICIARY);
        var sofia=actor(session,"sofia@legatum.demo",UserRole.BENEFICIARY);
        assertNull(workflows.state(miguel,family).event().notifiedAt());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.submitDocument(miguel,family,"IDENTITY_PROOF"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.reportEvent(investor,family));
        workflows.reportEvent(analyst,family);
        assertEquals("COMPLETED",workflows.state(miguel,family).timeline().getFirst().status());
        assertNotNull(workflows.state(sofia,family).event().notifiedAt());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.reportEvent(analyst,family));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->workflows.acknowledgeEvent(investor,family,"APP"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.acknowledgeEvent(miguel,family,"OTHER"));
        workflows.acknowledgeEvent(miguel,family,"ADVISOR");
        assertEquals("ADVISOR",workflows.state(miguel,family).event().contactChannel());
        assertNull(workflows.state(sofia,family).event().acknowledgedAt());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.decideReceipt(analyst,family,sofia.userId(),true,"Impedimento fictício"));
        workflows.decideReceipt(analyst,family,miguel.userId(),true,"Impedimento fictício");
        assertEquals("BLOCKED",workflows.state(miguel,family).event().receiptStatus());
        assertFalse(workflows.state(miguel,family).conditions().eligible());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->workflows.decideReceipt(investor,family,miguel.userId(),false,"Teste"));
        workflows.decideReceipt(analyst,family,miguel.userId(),false,"Impedimento esclarecido");
        assertEquals("CLEAR",workflows.state(miguel,family).event().receiptStatus());
        assertTrue(workflows.state(miguel,family).history().stream().anyMatch(h->h.action().contains("ciência")&&h.occurredAt()!=null));
        assertTrue(audit.verify(session).valid());
    }

    @Test void twoBeneficiariesHaveIndependentDocumentsAndOperations() {
        var session=sessions.create().sessionId();
        var owner=actor(session,"titular@legatum.demo",UserRole.INVESTOR);
        var analyst=actor(session,"analista@legatum.demo",UserRole.ANALYST);
        var operator=actor(session,"executor@legatum.demo",UserRole.OPERATOR);
        var firstSigner=actor(session,"confirmador@legatum.demo",UserRole.CONFIRMER);
        var secondSigner=actor(session,"confirmador2@legatum.demo",UserRole.CONFIRMER);
        var thirdSigner=actor(session,"confirmador3@legatum.demo",UserRole.CONFIRMER);
        assertEquals(3,jdbc.queryForObject("SELECT count(*) FROM users WHERE session_id=? AND role='CONFIRMER' AND active",Integer.class,session));
        var miguel=actor(session,"beneficiario@legatum.demo",UserRole.BENEFICIARY);
        var sofia=actor(session,"sofia@legatum.demo",UserRole.BENEFICIARY);
        var family="almeida";
        var asset=new DemoWorkflowController.AssetRequest("Teste","T",BigDecimal.ONE,BigDecimal.TEN);
        workflows.addAsset(owner,family,asset);
        assertEquals("CURRENT",workflows.addAsset(owner,family,asset).timeline().get(1).status());
        workflows.reportEvent(analyst,family);
        for(var person:java.util.List.of(miguel,sofia)) {
            var id=person.userId();
            workflows.acknowledgeEvent(person,family,"APP");
            var decisions=new java.util.LinkedHashMap<String,String>();
            for(var type:workflows.state(person,family).requiredDocuments()) {
                workflows.submitDocument(person,family,type);
                decisions.put(type,"APPROVED");
            }
            if(person==miguel) {
                assertTrue(workflows.state(sofia,family).documents().isEmpty());
                assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.state(sofia,family,id));
                assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.state(miguel,"moreau"));
            }
            decisions.put("IDENTITY_PROOF","REJECTED");
            workflows.review(analyst,family,id,decisions,"Correção");
            assertEquals("PENDING",workflows.submitDocument(person,family,"IDENTITY_PROOF").documents().stream()
                    .filter(d->d.type().equals("IDENTITY_PROOF")).findFirst().orElseThrow().status());
            decisions.put("IDENTITY_PROOF","APPROVED");
            workflows.review(analyst,family,id,decisions,"Verificado");
            workflows.confirm(firstSigner,family,id);
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.confirm(firstSigner,family,id));
            workflows.confirm(person==miguel?thirdSigner:secondSigner,family,id);
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.confirm(person==miguel?secondSigner:thirdSigner,family,id));
            workflows.condition(person,family,id,"contest","Verificar o plano");
            assertFalse(workflows.condition(person,family,id,"advance-clock",null).conditions().eligible());
            assertTrue(workflows.condition(analyst,family,id,"resolve","Verificado").conditions().eligible());
            if(person==miguel) {
                workflows.decideReceipt(analyst,family,id,true,"Impedimento fictício em análise");
                assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.requestOperation(person,family,
                        new DemoWorkflowController.OperationRequest("REDEMPTION",BigDecimal.TEN,null)));
                assertFalse(workflows.state(person,family).conditions().eligible());
                workflows.decideReceipt(analyst,family,id,false,"Impedimento esclarecido");
            }
            var available=workflows.state(person,family).beneficiaryAvailable();
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.requestOperation(person,family,
                    new DemoWorkflowController.OperationRequest("REDEMPTION",available.add(BigDecimal.ONE),null)));
            workflows.requestOperation(person,family,new DemoWorkflowController.OperationRequest("REDEMPTION",BigDecimal.TEN,null));
        }
        assertEquals(2,workflows.pending(operator).size());
        workflows.operate(operator,family,miguel.userId(),false);
        var prepared=workflows.prepareD9(operator,family,miguel.userId());
        assertEquals("PREPARED",prepared.status());
        assertEquals(prepared.id(),workflows.prepareD9(operator,family,miguel.userId()).id());
        assertEquals("BR",prepared.structureCountry());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                ()->workflows.prepareD9(owner,family,miguel.userId()));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->workflows.operate(operator,family,miguel.userId(),true));
        assertEquals("AUTHORIZED",workflows.state(operator,family,miguel.userId()).operationStatus());
        when(d9.submit(org.mockito.ArgumentMatchers.any())).thenReturn(
                new D9GatewayClient.Result("BLOCKED",null,"WALLET_NOT_APPROVED","Carteira não aprovada"),
                new D9GatewayClient.Result("PENDING","0x"+"a".repeat(64),null,null));
        assertEquals("BLOCKED",workflows.settleD9(operator,family,miguel.userId()).status());
        assertEquals("Carteira não aprovada",workflows.d9Intent(operator,family,miguel.userId()).rejectionReason());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->workflows.operate(operator,family,miguel.userId(),true));
        assertEquals("AUTHORIZED",workflows.state(operator,family,miguel.userId()).operationStatus());
        assertEquals("SUBMITTED",workflows.settleD9(operator,family,miguel.userId()).status());
        assertEquals("AUTHORIZED",workflows.state(operator,family,miguel.userId()).operationStatus());
        when(d9.reconcile(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new D9GatewayClient.Result("CONFIRMED","0x"+"a".repeat(64),null,null));
        assertEquals("CONFIRMED",workflows.settleD9(operator,family,miguel.userId()).status());
        assertEquals("EXECUTED",workflows.state(operator,family,miguel.userId()).operationStatus());
        assertEquals("CONFIRMED",workflows.settleD9(operator,family,miguel.userId()).status());
        for(var person:java.util.List.of(sofia)) {
            workflows.operate(operator,family,person.userId(),false);
            var state=workflows.operate(operator,family,person.userId(),true);
            assertTrue(state.timeline().stream().allMatch(s->s.status().equals("COMPLETED")));
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.operate(operator,family,person.userId(),true));
        }
        var finalState=workflows.state(miguel,family);
        assertEquals(0,new BigDecimal("100000").compareTo(finalState.totalValue()));
        assertTrue(finalState.history().stream().anyMatch(e->"D9 confirmou a operação".equals(e.action()) && e.occurredAt()!=null));
        assertTrue(workflows.pending(operator).isEmpty());
        assertTrue(audit.verify(session).valid());
    }

    @Test void onlyExpiredDisposableVisitsAreRemoved() {
        var expired=sessions.create().sessionId();
        var active=sessions.create().sessionId();
        jdbc.update("UPDATE demo_sessions SET created_at=NOW()-INTERVAL '2 days',expires_at=NOW()-INTERVAL '1 hour' WHERE id=?",expired);
        maintenance.removeExpiredVisits();
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM demo_sessions WHERE id=?",Integer.class,expired));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM demo_sessions WHERE id=?",Integer.class,active));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM demo_sessions WHERE id=?",Integer.class,new UUID(0,1)));
    }

    @Test void germanRuleRequiresFiscalOpinionAndHumanApproval() {
        var session=sessions.create().sessionId();
        var family="schneider";
        var person=actor(session,"anna@legatum.demo",UserRole.BENEFICIARY);
        var analyst=actor(session,"analista@legatum.demo",UserRole.ANALYST);
        workflows.addAsset(actor(session,"titular@legatum.demo",UserRole.INVESTOR),family,
                new DemoWorkflowController.AssetRequest("Teste","T",BigDecimal.ONE,BigDecimal.ONE));
        workflows.reportEvent(analyst,family);
        workflows.acknowledgeEvent(person,family,"PHONE");
        var decisions=new java.util.HashMap<String,String>();
        for(var type:workflows.state(person,family).requiredDocuments()){
            workflows.submitDocument(person,family,type); decisions.put(type,"APPROVED");
        }
        workflows.review(analyst,family,person.userId(),decisions,"Verificado");
        for(var email:java.util.List.of("confirmador@legatum.demo","confirmador2@legatum.demo"))
            workflows.confirm(actor(session,email,UserRole.CONFIRMER),family,person.userId());
        assertFalse(workflows.condition(person,family,person.userId(),"advance-clock",null).conditions().eligible());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->workflows.condition(analyst,family,person.userId(),"analysis","Verificado"));
        workflows.condition(analyst,family,person.userId(),"fiscal","Verificado");
        assertTrue(workflows.condition(analyst,family,person.userId(),"analysis","Verificado").conditions().eligible());
        var requested=workflows.requestOperation(person,family,new DemoWorkflowController.OperationRequest("PORTABILITY",BigDecimal.TEN,"Banco fictício"));
        assertEquals(0,requested.operation().penaltyAmount().signum());
    }
}
