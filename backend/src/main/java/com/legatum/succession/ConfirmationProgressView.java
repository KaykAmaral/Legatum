package com.legatum.succession;

import java.util.List;
import java.util.UUID;

public record ConfirmationProgressView(
        UUID caseId,
        String evidenceSetHash,
        int receivedConfirmations,
        int requiredConfirmations,
        boolean confirmedByActor,
        String caseStatus,
        List<ConfirmationView> confirmations) {
}
