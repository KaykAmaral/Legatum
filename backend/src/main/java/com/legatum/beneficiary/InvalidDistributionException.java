package com.legatum.beneficiary;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
public class InvalidDistributionException extends RuntimeException {

    public InvalidDistributionException(String message) {
        super(message);
    }
}
