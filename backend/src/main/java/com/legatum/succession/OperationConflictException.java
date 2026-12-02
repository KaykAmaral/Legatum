package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class OperationConflictException extends RuntimeException {
    OperationConflictException(String message) {
        super(message);
    }
}
