package com.legatum.demo;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(basePackageClasses=DemoWorkflowController.class)
class DemoErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail explain(ResponseStatusException error) {
        return ProblemDetail.forStatusAndDetail(error.getStatusCode(),error.getReason()==null?
                "O recurso solicitado está indisponível para este perfil.":error.getReason());
    }
}
