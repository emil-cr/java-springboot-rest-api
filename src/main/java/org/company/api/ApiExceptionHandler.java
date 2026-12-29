package org.company.api;

import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
    @ExceptionHandler(ApiException.class)
    ProblemDetail handle(ApiException exception) {
        LOG.warn("API request rejected: {}", exception.getMessage());
        return ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity(DataIntegrityViolationException exception) {
        if (exception.getMostSpecificCause() instanceof SQLException sql
                && ("23505".equals(sql.getSQLState()) || "23503".equals(sql.getSQLState()))) {
            LOG.warn("Database rejected conflicting change", exception);
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                    "The change conflicts with an existing resource or dependent resource.");
        }
        LOG.error("Unexpected database integrity failure", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Database operation failed.");
    }
}
