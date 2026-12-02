package com.legatum.portfolio;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class PortfolioNotEditableException extends RuntimeException {

    public PortfolioNotEditableException() {
        super("O patrimônio não pode mais ser alterado diretamente");
    }
}
