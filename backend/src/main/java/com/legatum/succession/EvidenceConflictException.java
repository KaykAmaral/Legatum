package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class EvidenceConflictException extends RuntimeException {
    EvidenceConflictException(String message) {
        super(message);
    }
}
