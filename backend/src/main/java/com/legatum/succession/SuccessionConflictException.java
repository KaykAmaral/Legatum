package com.legatum.succession;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class SuccessionConflictException extends RuntimeException {

    public SuccessionConflictException(String message) {
        super(message);
    }
}
