package com.unpar.scheduler.service;

import org.springframework.http.HttpStatus;

public class DosenException extends RuntimeException {

    private final HttpStatus status;

    public DosenException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static DosenException badRequest(String message) {
        return new DosenException(HttpStatus.BAD_REQUEST, message);
    }

    public static DosenException notFound(String message) {
        return new DosenException(HttpStatus.NOT_FOUND, message);
    }

    public static DosenException conflict(String message) {
        return new DosenException(HttpStatus.CONFLICT, message);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
