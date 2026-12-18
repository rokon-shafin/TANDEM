package com.tandem.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.ServletRequestBindingException;

import java.time.DateTimeException;
import java.util.NoSuchElementException;

/**
 * Renders the JSON error contract for /api/v1 requests only.
 *
 * <p>Scoped to {@code com.tandem.api} so the HTML error pages used by the web UI keep working.
 */
@RestControllerAdvice(assignableTypes = { ApiController.class })
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> api(ApiException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden(AccessDeniedException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "forbidden", "You do not have permission to perform that action.", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthorized(AuthenticationException ex, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication is required.", request);
    }

    @ExceptionHandler({NoSuchElementException.class, NoResourceFoundException.class})
    ResponseEntity<ApiError> notFound(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "not_found", "The requested record could not be found.", request);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class, DateTimeException.class,
            ConstraintViolationException.class, MethodArgumentTypeMismatchException.class,
            MethodArgumentNotValidException.class, BindException.class,
            HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MissingPathVariableException.class, MissingRequestHeaderException.class,
            ServletRequestBindingException.class})
    ResponseEntity<ApiError> invalid(Exception ex, HttpServletRequest request) {
        log.warn("Rejected invalid API request: {}", ex.getMessage());
        return build(HttpStatus.BAD_REQUEST, "invalid_request", "Check the submitted values and try again.", request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled API failure", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "server_error", "The request could not be completed.", request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String code, String message, HttpServletRequest request) {
        String requestId = request.getHeader("X-Request-ID");
        return ResponseEntity.status(status).body(ApiError.of(status.value(), code, message, requestId));
    }
}
