package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class JurisdictionConflictException extends RuntimeException {
    JurisdictionConflictException(String message) {
        super(message);
    }
}
