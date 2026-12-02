package com.legatum.beneficiary;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class SuccessionPlanConflictException extends RuntimeException {

    public SuccessionPlanConflictException(String message) {
        super(message);
    }
}
