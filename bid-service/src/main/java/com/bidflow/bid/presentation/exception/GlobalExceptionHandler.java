package com.bidflow.bid.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail handleResponseStatus(ResponseStatusException ex) {
        var status = HttpStatus.resolve(ex.getStatusCode().value());
        var httpStatus = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
        var message = ex.getReason() != null ? ex.getReason() : httpStatus.getReasonPhrase();
        var problem = ProblemDetail.forStatusAndDetail(httpStatus, message);
        problem.setProperty("message", message);
        return problem;
    }
}
