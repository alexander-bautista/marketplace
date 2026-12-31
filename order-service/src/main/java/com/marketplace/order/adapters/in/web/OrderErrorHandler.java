package com.marketplace.order.adapters.in.web;

import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Turns malformed order requests into 400 problem details with the {@code INVALID_REQUEST} code
 * (ADR 0003). Validation errors also name the offending fields.
 */
@RestControllerAdvice(assignableTypes = {OrderController.class, OrderQueryController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
class OrderErrorHandler {

    static final String INVALID_REQUEST = "INVALID_REQUEST";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidBody(MethodArgumentNotValidException e) {
        ProblemDetail problem = malformed("Invalid order request");
        List<Map<String, String>> errors = e.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", String.valueOf(error.getDefaultMessage())))
                .toList();
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(BadOrderRequestException.class)
    ProblemDetail badRequest(BadOrderRequestException e) {
        return malformed(e.getMessage());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ProblemDetail missingHeader(MissingRequestHeaderException e) {
        return malformed("Required header " + e.getHeaderName() + " is missing");
    }

    /** A value of the URL with the wrong type, such as an id that is not a UUID. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail wrongType(MethodArgumentTypeMismatchException e) {
        return malformed("Invalid value for " + e.getName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableBody(HttpMessageNotReadableException e) {
        return malformed("The request body is not valid JSON for an order");
    }

    private static ProblemDetail malformed(String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setTitle("Malformed request");
        problem.setProperty("code", INVALID_REQUEST);
        return problem;
    }
}
