package com.legatum.demo;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.legatum.audit.AuditService;
import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.succession.OperationEligibility;
import com.legatum.succession.OperationAmounts;

@Service
public class DemoWorkflowService {
    private final JdbcTemplate jdbc;
    private final AuthorizationPolicy authorization;
    private final AuditService audit;
    private final DemoJurisdictionCatalog catalog;
    private final D9GatewayClient d9;

    DemoWorkflowService(JdbcTemplate jdbc, AuthorizationPolicy authorization, AuditService audit,DemoJurisdictionCatalog catalog,D9GatewayClient d9) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.catalog=catalog;
        this.d9=d9;
    }

    private record Family(String familyId, UUID portfolioId, int stage, String rule) {
        List<String> required() {
            return com.legatum.succession.EvidenceType.forJurisdiction(rule).stream().map(Enum::name).toList();
        }
    }

    private Family family(AuthenticatedUser actor, String familyId, boolean lock) {
        return jdbc.query("""
                SELECT w.family_id,w.portfolio_id,w.stage,p.jurisdiction_code FROM demo_workflows w
                JOIN portfolios p ON p.id=w.portfolio_id AND p.session_id=w.session_id
                WHERE w.session_id=? AND w.family_id=? AND (? <> 'INVESTOR' OR p.investor_id=?)
                """ + (lock ? " FOR UPDATE OF w" : ""), (rs,n) -> new Family(rs.getString(1),
                    rs.getObject(2,UUID.class),rs.getInt(3),rs.getString(4)),
                actor.sessionId(),familyId,actor.role().name(),actor.userId()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public record AllocationView(String name,String relationship,BigDecimal percentage,UUID id,String email,String countryCode,
            int submitted,int approved,int rejected) {}

    private List<AllocationView> allocations(AuthenticatedUser actor, Family family) {
        return jdbc.query("""
                SELECT u.full_name,pb.relationship,pb.percentage,u.id,u.email,u.country_code,
                    count(d.id),count(d.id) FILTER (WHERE d.status='APPROVED'),count(d.id) FILTER (WHERE d.status='REJECTED')
                FROM succession_plans sp JOIN plan_beneficiaries pb ON pb.plan_id=sp.id
                JOIN users u ON u.id=pb.beneficiary_id
                LEFT JOIN demo_documents d ON d.session_id=u.session_id AND d.family_id=? AND d.beneficiary_id=u.id
                WHERE sp.portfolio_id=? AND sp.session_id=? AND sp.status='ACTIVE' AND (? <> 'BENEFICIARY' OR u.id=?)
                GROUP BY u.id,pb.id ORDER BY pb.percentage DESC,u.full_name,u.id
                """,(rs,n)->new AllocationView(rs.getString(1),rs.getString(2),rs.getBigDecimal(3),rs.getObject(4,UUID.class),
                    rs.getString(5),rs.getString(6).trim(),rs.getInt(7),rs.getInt(8),rs.getInt(9)),family.familyId(),
                    family.portfolioId(),actor.sessionId(),actor.role().name(),actor.userId());
    }

    private record Case(AuthenticatedUser actor, Family family, List<AllocationView> allocations,
            AllocationView person, List<String> required) {
        UUID session() { return actor.sessionId(); }
        UUID portfolio() { return family.portfolioId(); }
        UUID id() { return person.id(); }
    }

    private Case select(AuthenticatedUser actor,String familyId, UUID personId, boolean lock) {
        var family=family(actor,familyId,lock);
        var people=allocations(actor,family);
        var person=people.stream().filter(p -> personId==null || personId.equals(p.id())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int count=jdbc.queryForObject("SELECT required_document_count FROM demo_beneficiary_cases WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?",
                Integer.class,actor.sessionId(),family.portfolioId(),person.id());
        var required=com.legatum.succession.EvidenceType.forCount(count).stream().map(Enum::name).toList();
        return new Case(actor,family,people,person,required);
    }

    public record Conditions(int confirmations,int requiredConfirmations,boolean alreadyConfirmed,
            boolean requiresReview,boolean requiresFiscal,boolean fiscalApproved,boolean contestOpen,
            OffsetDateTime deadline,boolean periodClosed,boolean eligible,boolean legacyRevalidation,
            boolean adult,String structureCountry,String beneficiaryCountry,int majorityAge,int contestHours) {}
    private record Progress(String analysis,String operationStatus,String operationType,
            BigDecimal rate,OperationDetails operation,Conditions conditions) {}

    private Progress progress(Case c) {
        return jdbc.queryForObject("""
                SELECT c.*, c.requires_fiscal_opinion AS needs_fiscal,
                    (c.legacy_age_unknown OR EXISTS (SELECT 1 FROM users u WHERE u.session_id=c.session_id
                        AND u.id=c.beneficiary_id AND u.date_of_birth IS NOT NULL
                        AND EXTRACT(YEAR FROM age(CURRENT_DATE,u.date_of_birth))>=c.majority_age)) AS adult,
                    c.contest_deadline <= GREATEST(NOW(),c.simulated_at) AS closed,
                    (SELECT count(*) FROM demo_case_confirmations k WHERE (k.session_id,k.portfolio_id,k.beneficiary_id)=
                        (c.session_id,c.portfolio_id,c.beneficiary_id)) AS confirmations,
                    EXISTS(SELECT 1 FROM demo_case_confirmations k WHERE (k.session_id,k.portfolio_id,k.beneficiary_id)=
                        (c.session_id,c.portfolio_id,c.beneficiary_id) AND k.confirmer_id=?) AS signed
                FROM demo_beneficiary_cases c JOIN jurisdiction_rules r ON r.id=c.rule_id
                WHERE c.session_id=? AND c.portfolio_id=? AND c.beneficiary_id=?
                """,(rs,n)->{
                    int received=rs.getInt("confirmations"),required=rs.getInt("required_confirmations");
                    boolean review=rs.getBoolean("requires_analyst_review"),fiscal=rs.getBoolean("needs_fiscal"),
                            fiscalApproved=rs.getBoolean("fiscal_approved"),open=rs.getBoolean("contest_open"),closed=rs.getBoolean("closed");
                    var analysis=rs.getString("analysis_status");
                    boolean adult=rs.getBoolean("adult");
                    boolean eligible=adult && OperationEligibility.satisfied(c.person.approved()==c.required().size(),
                        received,required,closed,open,review,"APPROVED".equals(analysis),fiscal,fiscalApproved);
                    var conditions=new Conditions(received,required,rs.getBoolean("signed"),review,fiscal,fiscalApproved,open,
                        rs.getObject("contest_deadline",OffsetDateTime.class),closed,eligible,rs.getBoolean("legacy_revalidation"),
                        adult,rs.getString("structure_country_code"),rs.getString("beneficiary_country_code"),
                        rs.getInt("majority_age"),rs.getInt("contest_period_hours"));
                    var amount=rs.getBigDecimal("operation_amount");
                    var operation=amount==null?null:new OperationDetails(amount,rs.getBigDecimal("operation_penalty_rate"),
                        rs.getBigDecimal("operation_penalty_amount"),rs.getBigDecimal("operation_net_amount"),rs.getString("operation_destination"));
                    return new Progress(analysis,rs.getString("operation_status"),rs.getString("operation_type"),
                        rs.getBigDecimal("redemption_penalty"),operation,conditions);
                },c.actor.userId(),c.session(),c.portfolio(),c.id());
    }

    @Transactional(readOnly=true)
    public DemoState state(AuthenticatedUser actor,String familyId) { return state(actor,familyId,null); }
    @Transactional(readOnly=true)
    public DemoState state(AuthenticatedUser actor,String familyId,UUID person) { return view(select(actor,familyId,person,false)); }

    @Transactional
    public DemoState reportEvent(AuthenticatedUser actor,String familyId) {
        if(actor.role()!=UserRole.ANALYST && actor.role()!=UserRole.BENEFICIARY)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var f=family(actor,familyId,true);
        if(actor.role()==UserRole.BENEFICIARY) select(actor,familyId,actor.userId(),false);
        int changed=jdbc.update("""
                UPDATE demo_workflows SET event_reported_at=clock_timestamp(),event_reported_by=?,stage=GREATEST(stage,1)
                WHERE session_id=? AND family_id=? AND event_reported_at IS NULL
                """,actor.userId(),actor.sessionId(),familyId);
        if(changed==0) throw conflict("O evento já foi comunicado nesta jornada");
        jdbc.update("""
                UPDATE demo_beneficiary_cases SET notified_at=clock_timestamp()
                WHERE session_id=? AND portfolio_id=? AND notified_at IS NULL
                """,actor.sessionId(),f.portfolioId());
        var people=jdbc.query("SELECT beneficiary_id FROM demo_beneficiary_cases WHERE session_id=? AND portfolio_id=?",
                (rs,n)->rs.getObject(1,UUID.class),actor.sessionId(),f.portfolioId());
        for(var person:people) recordActivity(actor,f,person,"Comunicou o evento e enviou aviso interno");
        return state(actor,familyId,actor.role()==UserRole.BENEFICIARY?actor.userId():null);
    }

    @Transactional
    public DemoState acknowledgeEvent(AuthenticatedUser actor,String familyId,String channel) {
        requireRole(actor,UserRole.BENEFICIARY);
        if(!List.of("APP","PHONE","EMAIL","ADVISOR").contains(channel)) throw conflict("Selecione um canal de contato válido");
        var c=select(actor,familyId,actor.userId(),true);
        int changed=jdbc.update("""
                UPDATE demo_beneficiary_cases SET acknowledged_at=clock_timestamp(),contact_channel=?
                WHERE session_id=? AND portfolio_id=? AND beneficiary_id=? AND notified_at IS NOT NULL AND acknowledged_at IS NULL
                """,channel,c.session(),c.portfolio(),c.id());
        if(changed==0) throw conflict("Aguarde o aviso interno ou consulte uma ciência já registrada");
        activity(c,"Registrou ciência do aviso e contato por "+contactLabel(channel));
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState decideReceipt(AuthenticatedUser actor,String familyId,UUID person,boolean blocked,String reason) {
        requireRole(actor,UserRole.ANALYST);
        if(reason==null || reason.isBlank() || reason.length()>500) throw conflict("Informe uma justificativa de até 500 caracteres");
        var c=select(actor,familyId,person,true);
        if(!acknowledged(c)) throw conflict("Aguarde a ciência do beneficiário antes de decidir");
        if(!"NOT_REQUESTED".equals(progress(c).operationStatus())) throw conflict("Já existe uma operação solicitada");
        String status=blocked?"BLOCKED":"CLEAR";
        int changed=jdbc.update("""
                UPDATE demo_beneficiary_cases SET receipt_status=?,receipt_reason=?
                WHERE session_id=? AND portfolio_id=? AND beneficiary_id=? AND receipt_status<>?
                """,status,reason.trim(),c.session(),c.portfolio(),c.id(),status);
        if(changed==0) throw conflict("Essa decisão já está registrada");
        activity(c,blocked?"Registrou impedimento de recebimento direto":"Liberou recebimento direto após análise",
                Map.of("justificativa",reason.trim()));
        return state(actor,familyId,c.id());
    }

    private boolean acknowledged(Case c) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT notified_at IS NOT NULL AND acknowledged_at IS NOT NULL
                FROM demo_beneficiary_cases WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?
                """,Boolean.class,c.session(),c.portfolio(),c.id()));
    }

    private String contactLabel(String channel) {
        return switch(channel) { case "APP" -> "aplicativo"; case "PHONE" -> "telefone";
            case "EMAIL" -> "e-mail"; default -> "assessor"; };
    }

    private Map<UUID,BigDecimal> entitlements(UUID session, UUID portfolio, BigDecimal gross) {
        var shares=jdbc.query("""
                SELECT pb.beneficiary_id,pb.percentage FROM succession_plans sp
                JOIN plan_beneficiaries pb ON pb.plan_id=sp.id AND pb.session_id=sp.session_id
                WHERE sp.session_id=? AND sp.portfolio_id=? AND sp.status='ACTIVE'
                """,(rs,n)->new OperationAmounts.Share(rs.getObject(1,UUID.class),rs.getBigDecimal(2)),session,portfolio);
        return OperationAmounts.distribute(gross,shares);
    }

    private DemoState view(Case c) {
        var progress=progress(c);
        var conditions=progress.conditions();
        var event=jdbc.queryForObject("""
                SELECT w.event_reported_at,b.notified_at,b.acknowledged_at,b.contact_channel,b.receipt_status,b.receipt_reason
                FROM demo_workflows w JOIN demo_beneficiary_cases b ON b.session_id=w.session_id AND b.portfolio_id=w.portfolio_id
                WHERE w.session_id=? AND w.family_id=? AND b.beneficiary_id=?
                """,(rs,n)->new EventView(rs.getObject(1,OffsetDateTime.class),rs.getObject(2,OffsetDateTime.class),
                    rs.getObject(3,OffsetDateTime.class),rs.getString(4),rs.getString(5),rs.getString(6)),
                c.session(),c.family.familyId(),c.id());
        var rule=jdbc.queryForObject("""
                SELECT c.rule_explanation,s.code,s.version,b.code,b.version
                FROM demo_beneficiary_cases c JOIN jurisdiction_rules s ON s.id=c.structure_rule_id
                JOIN jurisdiction_rules b ON b.id=c.beneficiary_rule_id
                WHERE c.session_id=? AND c.portfolio_id=? AND c.beneficiary_id=?
                """,(rs,n)->new RuleView(rs.getString(1),rs.getString(2).trim(),rs.getInt(3),
                    rs.getString(4).trim(),rs.getInt(5)),c.session(),c.portfolio(),c.id());
        conditions=new Conditions(conditions.confirmations(),conditions.requiredConfirmations(),conditions.alreadyConfirmed(),
                conditions.requiresReview(),conditions.requiresFiscal(),conditions.fiscalApproved(),conditions.contestOpen(),
                conditions.deadline(),conditions.periodClosed(),conditions.eligible() && event.acknowledgedAt()!=null
                && "CLEAR".equals(event.receiptStatus()),conditions.legacyRevalidation(),conditions.adult(),
                conditions.structureCountry(),conditions.beneficiaryCountry(),conditions.majorityAge(),conditions.contestHours());
        var assets=jdbc.query("""
                SELECT name,symbol,quantity,unit_price,ROUND(quantity*unit_price,2) FROM assets
                WHERE session_id=? AND portfolio_id=? ORDER BY created_at,id
                """,(rs,n)->new AssetView(rs.getString(1),rs.getString(2),rs.getBigDecimal(3),rs.getBigDecimal(4),
                rs.getBigDecimal(5)),c.session(),c.portfolio());
        var gross=assets.stream().map(AssetView::marketValue).reduce(BigDecimal.ZERO,BigDecimal::add);
        var debited=jdbc.queryForObject("""
                SELECT COALESCE(SUM(operation_amount),0) FROM demo_beneficiary_cases
                WHERE session_id=? AND portfolio_id=? AND operation_status='EXECUTED'
                """,BigDecimal.class,c.session(),c.portfolio());
        var available=entitlements(c.session(),c.portfolio(),gross).get(c.id());
        boolean executed="EXECUTED".equals(progress.operationStatus());
        if(executed && progress.operation()!=null) available=available.subtract(progress.operation().amount()).max(BigDecimal.ZERO);
        var documents=jdbc.query("""
                SELECT type,status,review_reason,created_at,reviewed_at FROM demo_documents
                WHERE session_id=? AND family_id=? AND beneficiary_id=? AND type=ANY(string_to_array(?,',')) ORDER BY type
                """,(rs,n)->new DocumentView(rs.getString(1),rs.getString(2),rs.getString(3),
                rs.getObject(4,OffsetDateTime.class),rs.getObject(5,OffsetDateTime.class)),c.session(),c.family.familyId(),c.id(),String.join(",",c.required()));
        var history=jdbc.query("""
                SELECT u.full_name,u.role,h.action,h.occurred_at,u.email FROM demo_activity_history h JOIN users u ON u.id=h.actor_id
                WHERE h.session_id=? AND h.family_id=? AND (? <> 'BENEFICIARY' OR h.beneficiary_id=? OR h.actor_id=?)
                ORDER BY h.occurred_at DESC,h.id DESC
                """,(rs,n)->new ActivityView(rs.getString(1),rs.getString(2),rs.getString(3),rs.getObject(4,OffsetDateTime.class),rs.getString(5)),
                c.session(),c.family.familyId(),c.actor.role().name(),c.id(),c.actor.userId());
        boolean confirmed=conditions.confirmations()>=conditions.requiredConfirmations();
        var labels=List.of("Plano configurado","Documentos enviados","Evidências aprovadas","Confirmações independentes","Condições da jurisdição","Operação executada");
        boolean[] completed={c.family.stage()>0,c.person.submitted()==c.required().size(),
            c.person.approved()==c.required().size(),confirmed,conditions.eligible(),executed};
        int stage=0;
        while(stage<completed.length && (executed || completed[stage])) stage++;
        var timeline=new java.util.ArrayList<TimelineView>();
        for(int i=0;i<labels.size();i++) timeline.add(new TimelineView(i,labels.get(i),i<stage?"COMPLETED":i==stage?"CURRENT":"PENDING"));
        return new DemoState(c.family.familyId(),c.portfolio(),gross.subtract(debited),assets,c.allocations,documents,Math.min(stage,5),
                confirmed?"CONFIRMED":"PENDING",progress.analysis(),progress.operationStatus(),progress.operationType(),timeline,
                progress.rate(),progress.operation(),available,history,c.required(),c.id(),conditions,event,rule,d9Intent(c));
    }

    @Transactional
    public DemoState addAsset(AuthenticatedUser actor, String familyId,
            DemoWorkflowController.AssetRequest request) {
        requireRole(actor, UserRole.INVESTOR);
        var workflow = family(actor, familyId, true);
        jdbc.update("""
                INSERT INTO assets (id, session_id, portfolio_id, name, symbol, quantity, unit_price, currency)
                SELECT ?, ?, ?, ?, ?, ?, ?, currency FROM portfolios WHERE id = ? AND session_id = ?
                """, UUID.randomUUID(), actor.sessionId(), workflow.portfolioId(), request.name().trim(),
                request.symbol().trim().toUpperCase(Locale.ROOT), request.quantity(), request.unitPrice(),
                workflow.portfolioId(), actor.sessionId());
        jdbc.update("UPDATE demo_workflows SET stage=GREATEST(stage,1) WHERE session_id=? AND family_id=?", actor.sessionId(), familyId);
        recordActivity(actor, workflow, null, "Adicionou patrimônio");
        return state(actor, workflow.familyId());
    }

    @Transactional
    public DemoState updateAllocations(AuthenticatedUser actor, String familyId,
            DemoWorkflowController.AllocationRequest request) {
        requireRole(actor, UserRole.INVESTOR);
        var workflow = family(actor, familyId, true);
        var total = request.allocations().stream().map(DemoWorkflowController.AllocationItem::percentage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(new BigDecimal("100")) != 0) {
            throw conflict("A distribuição deve somar exatamente 100%");
        }
        var investorId = jdbc.queryForObject(
                "SELECT investor_id FROM portfolios WHERE id = ? AND session_id = ?", UUID.class,
                workflow.portfolioId(), actor.sessionId());
        var version = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) + 1 FROM succession_plans WHERE portfolio_id = ?",
                Integer.class, workflow.portfolioId());
        var existing = jdbc.query("""
                SELECT u.id, u.full_name FROM succession_plans sp
                JOIN plan_beneficiaries pb ON pb.plan_id = sp.id AND pb.session_id = sp.session_id
                JOIN users u ON u.id = pb.beneficiary_id AND u.session_id = pb.session_id
                WHERE sp.session_id = ? AND sp.portfolio_id = ? AND sp.status = 'ACTIVE'
                """, (rs, n) -> java.util.Map.entry(rs.getString("full_name"), rs.getObject("id", UUID.class)),
                actor.sessionId(), workflow.portfolioId());
        if (request.allocations().stream().map(a -> a.name().trim().toLowerCase(Locale.ROOT)).distinct().count() != request.allocations().size())
            throw conflict("Os nomes dos beneficiários devem ser diferentes");
        jdbc.update("UPDATE succession_plans SET status = 'SUPERSEDED' WHERE portfolio_id = ? AND status = 'ACTIVE'",
                workflow.portfolioId());
        var planId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO succession_plans
                    (id, session_id, portfolio_id, version, status, created_by, change_reason, effective_from)
                VALUES (?, ?, ?, ?, 'ACTIVE', ?, 'Distribuição atualizada na demonstração', NOW())
                """, planId, actor.sessionId(), workflow.portfolioId(), version, investorId);
        for (var item : request.allocations()) {
            var beneficiaryId = existing.stream().filter(e -> e.getKey().equals(item.name().trim())).map(java.util.Map.Entry::getValue).findFirst().orElse(null);
            if (beneficiaryId == null) {
                if (item.countryCode() == null || item.dateOfBirth() == null)
                    throw conflict("Informe o país e a data de nascimento do novo beneficiário");
                catalog.require(item.countryCode());
                beneficiaryId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO users (id, session_id, full_name, email, country_code, date_of_birth, role, active, password_hash)
                        SELECT ?, ?, ?, ?, ?, ?, 'BENEFICIARY', TRUE, password_hash FROM users WHERE session_id = ? AND id = ?
                        """, beneficiaryId, actor.sessionId(), item.name().trim(), "demo-" + beneficiaryId + "@legatum.demo", item.countryCode(), item.dateOfBirth(), actor.sessionId(), actor.userId());
                if (workflow.familyId().startsWith("custom-"))
                    jdbc.update("INSERT INTO demo_family_beneficiaries (session_id, family_id, beneficiary_id) VALUES (?, ?, ?)", actor.sessionId(), workflow.familyId(), beneficiaryId);
            }
            jdbc.update("UPDATE users SET active = TRUE WHERE session_id = ? AND id = ?", actor.sessionId(), beneficiaryId);
            jdbc.update("""
                    INSERT INTO plan_beneficiaries
                        (id, session_id, plan_id, beneficiary_id, relationship, percentage)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), actor.sessionId(), planId, beneficiaryId,
                    item.relationship().trim(), item.percentage());
        }
        jdbc.update("""
                UPDATE demo_beneficiary_cases c SET notified_at=w.event_reported_at
                FROM demo_workflows w WHERE w.session_id=c.session_id AND w.portfolio_id=c.portfolio_id
                AND w.session_id=? AND w.family_id=? AND w.event_reported_at IS NOT NULL AND c.notified_at IS NULL
                """,actor.sessionId(),familyId);
        jdbc.update("UPDATE demo_workflows SET stage=GREATEST(stage,1) WHERE session_id=? AND family_id=?", actor.sessionId(), familyId);
        var gross=jdbc.queryForObject("SELECT COALESCE(SUM(ROUND(quantity*unit_price,2)),0) FROM assets WHERE session_id=? AND portfolio_id=?",
                BigDecimal.class,actor.sessionId(),workflow.portfolioId());
        var portions=entitlements(actor.sessionId(),workflow.portfolioId(),gross);
        var commitments=jdbc.query("""
                SELECT beneficiary_id,operation_amount FROM demo_beneficiary_cases
                WHERE session_id=? AND portfolio_id=? AND operation_amount IS NOT NULL
                """,(rs,n)->Map.entry(rs.getObject(1,UUID.class),rs.getBigDecimal(2)),actor.sessionId(),workflow.portfolioId());
        if (commitments.stream().anyMatch(entry -> entry.getValue().compareTo(portions.getOrDefault(entry.getKey(),BigDecimal.ZERO))>0)) throw conflict("A nova distribuição precisa cobrir os valores já solicitados ou executados");
        recordActivity(actor, workflow, null, "Atualizou a distribuição do plano");
        return state(actor, workflow.familyId());
    }

    @Transactional
    public DemoState submitDocument(AuthenticatedUser actor,String familyId,String type) {
        requireRole(actor,UserRole.BENEFICIARY);
        var c=select(actor,familyId,actor.userId(),true);
        if(!acknowledged(c)) throw conflict("Registre sua ciência do aviso e o canal de contato antes de enviar documentos");
        if(c.family.stage()==0) throw conflict("O investidor precisa configurar o plano primeiro");
        if(!c.required().contains(type)) throw conflict("Documento não exigido nesta jurisdição");
        int changed=jdbc.update("""
                INSERT INTO demo_documents (session_id,family_id,beneficiary_id,type,submitted_by) VALUES (?,?,?,?,?)
                ON CONFLICT (session_id,family_id,beneficiary_id,type) DO UPDATE SET status='PENDING',submitted_by=EXCLUDED.submitted_by,
                    reviewed_by=NULL,review_reason=NULL,reviewed_at=NULL,created_at=clock_timestamp()
                WHERE demo_documents.status='REJECTED'
                """,c.session(),familyId,c.id(),type,actor.userId());
        if(changed>0) activity(c,"Enviou evidência: "+documentLabel(type));
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState review(AuthenticatedUser actor,String familyId,UUID person,Map<String,String> decisions,String reason) {
        requireRole(actor,UserRole.ANALYST);
        var c=select(actor,familyId,person,true);
        var current=progress(c);
        if(!"NOT_REQUESTED".equals(current.operationStatus()) && !current.conditions().legacyRevalidation()) throw conflict("A operação já foi solicitada");
        if(reason==null || reason.isBlank()) throw conflict("Informe a justificativa da revisão");
        if(!decisions.keySet().equals(java.util.Set.copyOf(c.required()))) throw conflict("Revise todos os documentos exigidos");
        boolean changed=false;
        for(String type:c.required()) {
            String status=decision(decisions.get(type));
            var old=jdbc.query("SELECT status FROM demo_documents WHERE session_id=? AND family_id=? AND beneficiary_id=? AND type=?",
                (rs,n)->rs.getString(1),c.session(),familyId,c.id(),type).stream().findFirst().orElseThrow(()->conflict("Aguarde o envio de todos os documentos"));
            jdbc.update("""
                    UPDATE demo_documents SET status=?,review_reason=?,reviewed_by=?,reviewed_at=clock_timestamp()
                    WHERE session_id=? AND family_id=? AND beneficiary_id=? AND type=?
                    """,status,reason.trim(),actor.userId(),c.session(),familyId,c.id(),type);
            if(!old.equals(status)){
                changed=true;
                activity(c,("APPROVED".equals(status)?"Aprovou evidência: ":"Rejeitou evidência: ")+documentLabel(type));
            }
        }
        if(changed){
            jdbc.update("DELETE FROM demo_case_confirmations WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?",c.session(),c.portfolio(),c.id());
            jdbc.update("""
                    UPDATE demo_beneficiary_cases SET analysis_status='PENDING',fiscal_approved=FALSE,contest_deadline=NULL,simulated_at=NULL
                    WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?
                    """,c.session(),c.portfolio(),c.id());
        }
        activity(c,"Enviou a revisão documental");
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState confirm(AuthenticatedUser actor,String familyId,UUID person) {
        requireRole(actor,UserRole.CONFIRMER);
        var c=select(actor,familyId,person,true);
        if(c.person.approved()!=c.required().size()) throw conflict("Todas as evidências exigidas precisam estar aprovadas");
        var conditions=progress(c).conditions();
        if(conditions.alreadyConfirmed() || conditions.confirmations()>=conditions.requiredConfirmations()) throw conflict("Confirmação já registrada");
        jdbc.update("INSERT INTO demo_case_confirmations (session_id,portfolio_id,beneficiary_id,confirmer_id) VALUES (?,?,?,?)",
                c.session(),c.portfolio(),c.id(),actor.userId());
        if(conditions.confirmations()+1==conditions.requiredConfirmations())
            jdbc.update("""
                    UPDATE demo_beneficiary_cases c SET contest_deadline=NOW()+c.contest_period_hours*INTERVAL '1 hour'
                    WHERE c.session_id=? AND c.portfolio_id=? AND c.beneficiary_id=?
                    """,c.session(),c.portfolio(),c.id());
        activity(c,"Registrou confirmação independente");
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState condition(AuthenticatedUser actor,String familyId,UUID person,String action,String reason) {
        requireRole(actor,switch(action) {
            case "contest","advance-clock" -> UserRole.BENEFICIARY;
            case "resolve","fiscal","analysis" -> UserRole.ANALYST;
            default -> throw conflict("Ação desconhecida");
        });
        var c=select(actor,familyId,person,true);
        var progress=progress(c);
        var rule=progress.conditions();
        if(rule.confirmations()<rule.requiredConfirmations()) throw conflict("Aguarde as duas confirmações independentes");
        if("EXECUTED".equals(progress.operationStatus())) throw conflict("O processo está concluído");
        String assignment;
        String label;
        switch(action) {
            case "contest" -> {
                if(rule.periodClosed()||rule.contestOpen()) throw conflict("O prazo terminou ou já existe uma contestação aberta");
                assignment="contest_open=TRUE"; label="Abriu contestação";
            }
            case "resolve" -> {
                if(!rule.contestOpen()) throw conflict("Não há contestação aberta");
                assignment="contest_open=FALSE"; label="Resolveu a contestação";
            }
            case "advance-clock" -> {
                if(rule.periodClosed()) throw conflict("O prazo já terminou");
                assignment="simulated_at=contest_deadline"; label="Avançou o relógio fictício até o fim do prazo";
            }
            case "fiscal" -> {
                if(!rule.requiresFiscal()||rule.fiscalApproved()) throw conflict("Parecer fiscal indisponível");
                assignment="fiscal_approved=TRUE"; label="Registrou parecer fiscal favorável";
            }
            case "analysis" -> {
                if(!rule.requiresReview()||"APPROVED".equals(progress.analysis())||!rule.periodClosed()||rule.contestOpen()
                        ||rule.requiresFiscal()&&!rule.fiscalApproved()) throw conflict("Confira as condições da jurisdição antes de concluir a análise");
                assignment="analysis_status='APPROVED'"; label="Aprovou a análise";
            }
            default -> throw conflict("Ação desconhecida");
        }
        if(!"advance-clock".equals(action) && (reason==null || reason.isBlank())) throw conflict("Informe uma justificativa");
        jdbc.update("UPDATE demo_beneficiary_cases SET "+assignment+" WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?",c.session(),c.portfolio(),c.id());
        activity(c,label,reason==null?Map.of():Map.of("justificativa",reason.trim()));
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState requestOperation(AuthenticatedUser actor,String familyId,DemoWorkflowController.OperationRequest request) {
        requireRole(actor,UserRole.BENEFICIARY);
        var c=select(actor,familyId,actor.userId(),true);
        var current=view(c);
        if(!current.conditions().adult()) throw conflict("Operação bloqueada até a maioridade fictícia aplicável");
        if("BLOCKED".equals(current.event().receiptStatus())) throw conflict("Recebimento direto impedido. Consulte a decisão justificada do analista");
        if(!current.conditions().eligible() || !"NOT_REQUESTED".equals(current.operationStatus()))
            throw conflict("Conclua as condições desta jornada antes de solicitar uma operação");
        var amount=request.amount();
        if(amount==null || amount.signum()<=0 || amount.scale()>2 || amount.compareTo(current.beneficiaryAvailable())>0 || amount.compareTo(current.totalValue())>0)
            throw conflict("Informe um valor positivo dentro da sua parcela");
        boolean redemption="REDEMPTION".equals(request.type());
        var destination=request.destination()==null?null:request.destination().trim();
        if(redemption && destination!=null && !destination.isEmpty() || !redemption && (!"PORTABILITY".equals(request.type()) || destination==null || destination.isEmpty()))
            throw conflict("Confira o tipo da operação e a instituição de destino");
        var rate=redemption?current.redemptionRate():BigDecimal.ZERO;
        var penalty=OperationAmounts.penalty(amount,rate);
        jdbc.update("""
                UPDATE demo_beneficiary_cases SET operation_status='REQUESTED',operation_type=?,operation_amount=?,
                    operation_penalty_rate=?,operation_penalty_amount=?,operation_net_amount=?,operation_destination=?
                WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?
                """,request.type(),amount,rate,penalty,amount.subtract(penalty),destination,c.session(),c.portfolio(),c.id());
        activity(c,redemption?"Solicitou resgate":"Solicitou portabilidade",Map.of("valor",amount,"desconto",penalty));
        return state(actor,familyId,c.id());
    }

    @Transactional
    public DemoState operate(AuthenticatedUser actor,String familyId,UUID person,boolean execute) {
        requireRole(actor,UserRole.OPERATOR);
        var c=select(actor,familyId,person,true);
        var state=view(c);
        if(execute && (d9.enabled() || d9Intent(c)!=null))
            throw conflict("Esta operação foi preparada para D9; use a confirmação regulada");
        if(!(execute?"AUTHORIZED":"REQUESTED").equals(state.operationStatus()))
            throw conflict("O estado da operação mudou. Atualize os processos");
        if(!state.conditions().eligible() || state.operation()==null || state.operation().amount().compareTo(state.beneficiaryAvailable())>0 || state.operation().amount().compareTo(state.totalValue())>0)
            throw conflict("As condições ou a parcela disponível mudaram");
        jdbc.update("UPDATE demo_beneficiary_cases SET operation_status=?,legacy_revalidation=FALSE WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?",
                execute?"EXECUTED":"AUTHORIZED",c.session(),c.portfolio(),c.id());
        activity(c,execute?"Executou a operação":"Autorizou a operação",Map.of("valor",state.operation().amount()));
        return state(actor,familyId,c.id());
    }

    public record D9Intent(UUID id,String status,String operationType,BigDecimal amount,String currency,
            String structureCountry,String beneficiaryCountry,String rejectionCode,String rejectionReason,
            String transactionReference,String recipientWallet) {}

    @Transactional
    public D9Intent prepareD9(AuthenticatedUser actor,String familyId,UUID person) {
        return prepareD9(actor,familyId,person,null);
    }

    @Transactional
    public D9Intent prepareD9(AuthenticatedUser actor,String familyId,UUID person,String recipientWallet) {
        requireRole(actor,UserRole.OPERATOR);
        var c=select(actor,familyId,person,true);
        var state=view(c);
        var existing=d9Intent(c);
        if(existing!=null) return existing;
        if(!"AUTHORIZED".equals(state.operationStatus()) || !state.conditions().eligible()
                || state.operation()==null || state.operation().amount().compareTo(state.beneficiaryAvailable())>0
                || state.operation().amount().compareTo(state.totalValue())>0)
            throw conflict("A operação não está autorizada ou as condições mudaram");
        if("PORTABILITY".equals(state.operationType()) &&
                (recipientWallet==null || !recipientWallet.matches("0x[0-9a-fA-F]{40}")))
            throw conflict("Informe uma carteira de destino válida e aprovada no D9");
        jdbc.update("""
                INSERT INTO d9_transfer_intents(session_id,portfolio_id,beneficiary_id,operation_type,
                    amount,currency,structure_country,beneficiary_country,structure_rule_id,beneficiary_rule_id,recipient_wallet)
                SELECT c.session_id,c.portfolio_id,c.beneficiary_id,c.operation_type,c.operation_amount,
                    p.currency,c.structure_country_code,c.beneficiary_country_code,c.structure_rule_id,c.beneficiary_rule_id,?
                FROM demo_beneficiary_cases c JOIN portfolios p ON p.session_id=c.session_id AND p.id=c.portfolio_id
                WHERE c.session_id=? AND c.portfolio_id=? AND c.beneficiary_id=? AND c.operation_status='AUTHORIZED'
                """,recipientWallet,c.session(),c.portfolio(),c.id());
        activity(c,"Preparou operação para integração D9");
        return d9Intent(c);
    }

    @Transactional(readOnly=true)
    public D9Intent d9Intent(AuthenticatedUser actor,String familyId,UUID person) {
        requireRole(actor,UserRole.OPERATOR);
        return d9Intent(select(actor,familyId,person,false));
    }

    public boolean d9Available(AuthenticatedUser actor) {
        requireRole(actor,UserRole.OPERATOR);
        return d9.enabled();
    }

    private D9Intent d9Intent(Case c) {
        return jdbc.query("""
                SELECT id,status,operation_type,amount,currency,structure_country,beneficiary_country,
                    rejection_code,rejection_reason,transaction_reference,recipient_wallet
                FROM d9_transfer_intents WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?
                """,(rs,n)->new D9Intent(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),
                    rs.getBigDecimal(4),rs.getString(5).trim(),rs.getString(6).trim(),rs.getString(7).trim(),
                    rs.getString(8),rs.getString(9),rs.getString(10),rs.getString(11)),c.session(),c.portfolio(),c.id())
                .stream().findFirst().orElse(null);
    }

    @Transactional
    public D9Intent settleD9(AuthenticatedUser actor,String familyId,UUID person) {
        requireRole(actor,UserRole.OPERATOR);
        var c=select(actor,familyId,person,true);
        var intent=d9Intent(c);
        if(intent==null) throw conflict("Prepare a operação D9 antes de enviar");
        if("CONFIRMED".equals(intent.status())) return intent;
        var state=view(c);
        if(!"AUTHORIZED".equals(state.operationStatus()) || !state.conditions().eligible()
                || state.operation()==null || state.operation().amount().compareTo(intent.amount())!=0
                || intent.amount().compareTo(state.beneficiaryAvailable())>0
                || intent.amount().compareTo(state.totalValue())>0)
            throw conflict("As condições ou a parcela disponível mudaram");
        var transfer=new D9GatewayClient.Transfer(intent.id(),intent.operationType(),intent.amount().toPlainString(),
                intent.currency(),intent.structureCountry(),intent.beneficiaryCountry(),intent.recipientWallet());
        var result="SUBMITTED".equals(intent.status()) || "RECONCILIATION_REQUIRED".equals(intent.status())
                ? d9.reconcile(transfer,intent.transactionReference()) : d9.submit(transfer);
        if("BLOCKED".equals(result.status())) {
            jdbc.update("""
                UPDATE d9_transfer_intents SET status='BLOCKED',rejection_code=?,rejection_reason=?,updated_at=NOW()
                WHERE id=?
                """,result.code(),result.reason(),intent.id());
            activity(c,"D9 bloqueou a operação",Map.of("código",result.code()));
        } else if("CONFIRMED".equals(result.status())) {
            jdbc.update("""
                UPDATE d9_transfer_intents SET status='CONFIRMED',transaction_reference=?,
                    rejection_code=NULL,rejection_reason=NULL,updated_at=NOW() WHERE id=?
                """,result.transactionReference(),intent.id());
            jdbc.update("UPDATE demo_beneficiary_cases SET operation_status='EXECUTED',legacy_revalidation=FALSE WHERE session_id=? AND portfolio_id=? AND beneficiary_id=?",
                    c.session(),c.portfolio(),c.id());
            activity(c,"D9 confirmou a operação",Map.of("transação",result.transactionReference(),"operação",intent.id().toString()));
        } else {
            jdbc.update("""
                UPDATE d9_transfer_intents SET status=?,transaction_reference=COALESCE(?,transaction_reference),
                    rejection_code=NULL,rejection_reason=NULL,updated_at=NOW() WHERE id=?
                ""","PENDING".equals(result.status())?"SUBMITTED":result.status(),result.transactionReference(),intent.id());
            activity(c,"Aguardando confirmação D9",Map.of("operação",intent.id().toString()));
        }
        return d9Intent(c);
    }

    public record PendingOperation(String familyId,String familyName,UUID beneficiaryId,String beneficiaryName,
            String currency,String operationStatus,String operationType,BigDecimal amount,
            String d9Status,String d9Reference,String d9Reason) {}
    @Transactional(readOnly=true)
    public List<PendingOperation> pending(AuthenticatedUser actor) {
        requireRole(actor,UserRole.OPERATOR);
        return jdbc.query("""
                SELECT w.family_id,p.name,u.id,u.full_name,p.currency,c.operation_status,c.operation_type,c.operation_amount,
                    d.status,d.transaction_reference,d.rejection_reason
                FROM demo_beneficiary_cases c JOIN demo_workflows w ON w.portfolio_id=c.portfolio_id
                JOIN portfolios p ON p.id=w.portfolio_id JOIN users u ON u.id=c.beneficiary_id
                LEFT JOIN d9_transfer_intents d ON d.session_id=c.session_id AND d.portfolio_id=c.portfolio_id
                    AND d.beneficiary_id=c.beneficiary_id
                WHERE c.session_id=? AND c.operation_status IN ('REQUESTED','AUTHORIZED') ORDER BY p.name,u.full_name
                """,(rs,n)->new PendingOperation(rs.getString(1),rs.getString(2),rs.getObject(3,UUID.class),rs.getString(4),
                    rs.getString(5),rs.getString(6),rs.getString(7),rs.getBigDecimal(8),rs.getString(9),rs.getString(10),rs.getString(11)),actor.sessionId());
    }

    private void activity(Case c,String action) { activity(c,action,Map.of()); }
    private void activity(Case c,String action,Map<String,?> details) { recordActivity(c.actor,c.family,c.id(),action,details); }
    private void recordActivity(AuthenticatedUser actor,Family family,UUID beneficiary,String action) {
        recordActivity(actor,family,beneficiary,action,Map.of());
    }
    private void recordActivity(AuthenticatedUser actor,Family family,UUID beneficiary,String action,Map<String,?> details) {
        var id=UUID.randomUUID();
        jdbc.update("""
                INSERT INTO demo_activity_history (id,session_id,family_id,actor_id,beneficiary_id,action,occurred_at)
                VALUES (?,?,?,?,?,?,clock_timestamp())
                """,id,actor.sessionId(),family.familyId(),actor.userId(),beneficiary,action);
        var data=new java.util.HashMap<String,Object>(details);
        data.put("family",family.familyId());
        data.put("activity",action);
        if(beneficiary!=null) data.put("beneficiary",beneficiary.toString());
        audit.record(actor,"DEMO_ACTIVITY","DEMO_WORKFLOW",id,null,null,null,null,data);
    }

    private void requireRole(AuthenticatedUser actor, UserRole role) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), role);
    }

    private String documentLabel(String type) {
        return switch (type) {
            case "DEATH_NOTIFICATION" -> "comunicação do evento";
            case "IDENTITY_PROOF" -> "comprovação de identidade";
            case "RELATIONSHIP_PROOF" -> "comprovação de vínculo";
            case "ADDITIONAL_PROOF_1" -> "evidência adicional fictícia 1";
            case "ADDITIONAL_PROOF_2" -> "evidência adicional fictícia 2";
            default -> type;
        };
    }

    private String decision(String value) {
        var decision = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED").contains(decision)) throw conflict("Decisão inválida");
        return decision;
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    public record DemoState(String familyId, UUID portfolioId, BigDecimal totalValue, List<AssetView> assets,
            List<AllocationView> allocations, List<DocumentView> documents, int stage,
            String confirmationStatus, String analysisStatus, String operationStatus,
            String operationType, List<TimelineView> timeline, BigDecimal redemptionRate, OperationDetails operation,
            BigDecimal beneficiaryAvailable, List<ActivityView> history, List<String> requiredDocuments, UUID beneficiaryId, Conditions conditions,
            EventView event,RuleView rule,D9Intent d9) {}
    public record RuleView(String explanation,String structureCode,int structureVersion,
            String beneficiaryCode,int beneficiaryVersion) {}
    public record EventView(OffsetDateTime reportedAt,OffsetDateTime notifiedAt,OffsetDateTime acknowledgedAt,
            String contactChannel,String receiptStatus,String receiptReason) {}
    public record ActivityView(String actorName, String actorRole, String action, OffsetDateTime occurredAt, String actorEmail) {}
    public record OperationDetails(BigDecimal amount, BigDecimal penaltyRate, BigDecimal penaltyAmount,
            BigDecimal netAmount, String destination) {}
    public record AssetView(String name, String symbol, BigDecimal quantity, BigDecimal unitPrice,
            BigDecimal marketValue) {}
    public record DocumentView(String type, String status, String reason, OffsetDateTime submittedAt,
            OffsetDateTime reviewedAt) {}
    public record TimelineView(int step, String label, String status) {}
}
