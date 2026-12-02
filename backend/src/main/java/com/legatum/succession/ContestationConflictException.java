package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class ContestationConflictException extends RuntimeException {
    ContestationConflictException(String message) {
        super(message);
    }
}
