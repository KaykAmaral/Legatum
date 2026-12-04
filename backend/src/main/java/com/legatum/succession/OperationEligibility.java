package com.legatum.succession;

/** Conditions checked before moving a simulated asset. */
public final class OperationEligibility {
    private OperationEligibility() {}

    public static boolean satisfied(boolean documentsApproved,int confirmations,int requiredConfirmations,
            boolean deadlineClosed,boolean openContestation,boolean requiresReview,boolean reviewApproved,
            boolean requiresFiscalOpinion,boolean fiscalApproved) {
        return documentsApproved && confirmations >= requiredConfirmations && deadlineClosed && !openContestation
                && (!requiresReview || reviewApproved) && (!requiresFiscalOpinion || fiscalApproved);
    }
}
