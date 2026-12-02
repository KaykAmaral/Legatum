package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class ConfirmationConflictException extends RuntimeException {
    ConfirmationConflictException(String message) {
        super(message);
    }
}
