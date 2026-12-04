package com.legatum.succession;

import java.util.List;

public enum EvidenceType {
    DEATH_NOTIFICATION, IDENTITY_PROOF, RELATIONSHIP_PROOF, ADDITIONAL_PROOF_1, ADDITIONAL_PROOF_2;

    private static final List<EvidenceType> ORDERED=List.of(DEATH_NOTIFICATION, IDENTITY_PROOF,
            RELATIONSHIP_PROOF, ADDITIONAL_PROOF_1, ADDITIONAL_PROOF_2);

    public static List<EvidenceType> forJurisdiction(String code) {
        return forCount(switch(code) {
            case "A" -> 5;
            case "B" -> 3;
            case "C" -> 2;
            default -> throw new IllegalArgumentException("Jurisdição desconhecida");
        });
    }

    public static List<EvidenceType> forCount(int count) {
        if(count!=2 && count!=3 && count!=5) throw new IllegalArgumentException("Conjunto documental inválido");
        return ORDERED.subList(0,count);
    }
}
