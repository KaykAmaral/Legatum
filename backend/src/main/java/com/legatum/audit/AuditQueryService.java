package com.legatum.audit;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.legatum.auth.AuthenticatedUser;
import com.legatum.auth.AuthorizationPolicy;
import com.legatum.auth.UserRole;
import com.legatum.succession.SuccessionService;

@Service
public class AuditQueryService {

    private final AuditService audit;
    private final SuccessionService succession;
    private final AuthorizationPolicy authorization;

    AuditQueryService(
            AuditService audit,
            SuccessionService succession,
            AuthorizationPolicy authorization) {
        this.audit = audit;
        this.succession = succession;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public List<AuditEventView> findByCase(AuthenticatedUser actor, UUID caseId) {
        succession.findAccessibleCase(actor, caseId);
        return audit.findByCase(caseId, actor.sessionId());
    }

    @Transactional(readOnly = true)
    public AuditReportView report(AuthenticatedUser actor, UUID caseId) {
        succession.findAccessibleCase(actor, caseId);
        return audit.report(caseId, actor.sessionId());
    }

    @Transactional(readOnly = true)
    public AuditVerificationView verify(AuthenticatedUser actor) {
        authorization.requireSessionAndRole(actor, actor.sessionId(), UserRole.ANALYST);
        return audit.verify(actor.sessionId());
    }
}
