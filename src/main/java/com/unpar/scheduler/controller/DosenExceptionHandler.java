package com.unpar.scheduler.controller;

import com.unpar.scheduler.service.DosenException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

// Satu bentuk JSON {"message": ...} untuk galat bisnis portal dosen. Controller lain tidak terpengaruh.
@RestControllerAdvice(assignableTypes = {
    DosenDashboardController.class,
    JadwalPribadiDosenController.class,
    JadwalMengawasController.class,
    KelompokController.class,
    PenjadwalanController.class
})
public class DosenExceptionHandler {

    @ExceptionHandler(DosenException.class)
    public ResponseEntity<Map<String, String>> handleDosenException(DosenException ex) {
        return ResponseEntity.status(ex.getStatus()).body(Map.of("message", ex.getMessage()));
    }
}
