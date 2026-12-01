package com.unpar.scheduler.exception;

import org.springframework.http.HttpStatus;

/**
 * Kesalahan bisnis pada fitur admin (data tidak ditemukan, konflik, permintaan tidak valid).
 */
public class AdminException extends RuntimeException {

    private final HttpStatus status;

    private AdminException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static AdminException badRequest(String message) {
        return new AdminException(HttpStatus.BAD_REQUEST, message);
    }

    public static AdminException notFound(String message) {
        return new AdminException(HttpStatus.NOT_FOUND, message);
    }

    public static AdminException conflict(String message) {
        return new AdminException(HttpStatus.CONFLICT, message);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
