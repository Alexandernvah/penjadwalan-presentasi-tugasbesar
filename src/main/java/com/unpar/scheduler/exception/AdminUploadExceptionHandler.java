package com.unpar.scheduler.exception;

import com.unpar.scheduler.dto.admin.ApiErrorDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.List;

/**
 * Batas ukuran unggahan dilanggar saat request multipart di-parse, yaitu sebelum controller dipilih,
 * sehingga advice yang dibatasi per-controller tidak terjangkau. Handler ini khusus exception tersebut
 * dan tidak menyentuh exception lain milik fitur mana pun.
 */
@RestControllerAdvice
public class AdminUploadExceptionHandler {

    private static final String BATAS_UKURAN = "25 MB";

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorDTO> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new ApiErrorDTO(
            ImportException.Kode.FORMAT_FILE.name(),
            "Ukuran file melebihi batas maksimum " + BATAS_UKURAN + ".",
            1,
            List.of()
        ));
    }
}
