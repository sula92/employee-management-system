package com.demo.department.exception;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    private ProblemDetail problem(HttpStatus status, String message) {
        return ProblemDetail.forStatusAndDetail(status, message);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail notFound(ResourceNotFoundException ex) { return problem(HttpStatus.NOT_FOUND, ex.getMessage()); }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail noRoute(NoResourceFoundException ex) { return problem(HttpStatus.NOT_FOUND, "Resource not found"); }

    @ExceptionHandler({DuplicateResourceException.class, DepartmentInUseException.class})
    ProblemDetail conflict(RuntimeException ex) { return problem(HttpStatus.CONFLICT, ex.getMessage()); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex) {
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Request validation failed");
        detail.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage()).toList());
        return detail;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, PropertyReferenceException.class})
    ProblemDetail malformed(Exception ex) { return problem(HttpStatus.BAD_REQUEST, "Malformed request"); }

    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    ProblemDetail databaseConflict(Exception ex) {
        log.warn("Database constraint or concurrency conflict: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "The operation conflicts with existing or concurrently modified data");
    }

    @ExceptionHandler({DownstreamUnavailableException.class, CallNotPermittedException.class, RestClientException.class,
            BulkheadFullException.class, TaskRejectedException.class, TimeoutException.class})
    ProblemDetail unavailable(Exception ex) {
        log.warn("Downstream service unavailable: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "A required service is unavailable");
    }

    @ExceptionHandler(HttpClientErrorException.class)
    ProblemDetail clientError(HttpClientErrorException ex) {
        log.warn("Downstream service rejected request with status {}", ex.getStatusCode());
        return problem(HttpStatus.BAD_REQUEST, "A downstream service rejected the request");
    }

    @ExceptionHandler(RequestNotPermitted.class)
    ProblemDetail rateLimited(RequestNotPermitted ex) {
        log.warn("Employee lookup rate limit exceeded"); // Log rejection without exposing request data.
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Employee lookup rate limit exceeded"); // Report overload explicitly.
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        log.error("Unexpected request failure: {}", ex.getClass().getName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }
}
