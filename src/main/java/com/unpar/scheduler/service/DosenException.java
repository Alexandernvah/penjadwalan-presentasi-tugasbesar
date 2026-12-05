package com.unpar.scheduler.service;

import org.springframework.http.HttpStatus;

/**
 * Kesalahan bisnis pada portal dosen (identitas tidak dikenali, kelas atau kelompok tidak ditemukan,
 * data wajib belum diisi). Diterjemahkan menjadi JSON {"message": ...} oleh DosenExceptionHandler.
 */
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

    public HttpStatus getStatus() {
        return status;
    }
}
