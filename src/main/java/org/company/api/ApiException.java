package org.company.api;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
    public HttpStatus status() { return status; }
    static ApiException notFound(String resource) { return new ApiException(HttpStatus.NOT_FOUND, resource + " was not found."); }
    static ApiException conflict(String message) { return new ApiException(HttpStatus.CONFLICT, message); }
    static ApiException invalid(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }
}
