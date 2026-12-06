package com.unpar.scheduler.exception;

import com.unpar.scheduler.controller.AdminAkunController;
import com.unpar.scheduler.controller.AdminDosenController;
import com.unpar.scheduler.controller.AdminImportController;
import com.unpar.scheduler.controller.AdminJadwalController;
import com.unpar.scheduler.controller.AdminMahasiswaController;
import com.unpar.scheduler.controller.AdminMasterDataController;
import com.unpar.scheduler.controller.AdminMataKuliahController;
import com.unpar.scheduler.controller.AdminPesertaKelasController;
import com.unpar.scheduler.dto.admin.ApiErrorDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;

/**
 * Penerjemah exception fitur admin menjadi respons JSON {@link ApiErrorDTO}.
 * Dibatasi hanya untuk controller admin sehingga perilaku controller fitur lain tidak berubah.
 */
@RestControllerAdvice(assignableTypes = {
    AdminImportController.class,
    AdminMasterDataController.class,
    AdminAkunController.class,
    AdminDosenController.class,
    AdminMahasiswaController.class,
    AdminMataKuliahController.class,
    AdminJadwalController.class,
    AdminPesertaKelasController.class
})
public class AdminExceptionHandler {

    @ExceptionHandler(ImportException.class)
    public ResponseEntity<ApiErrorDTO> handleImport(ImportException ex) {
        HttpStatus status = ex.getKode() == ImportException.Kode.DATA_TIDAK_VALID
            ? HttpStatus.UNPROCESSABLE_ENTITY
            : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(
            new ApiErrorDTO(ex.getKode().name(), ex.getMessage(), ex.getTotalError(), ex.getErrors())
        );
    }

    @ExceptionHandler(AdminException.class)
    public ResponseEntity<ApiErrorDTO> handleAdmin(AdminException ex) {
        return ResponseEntity.status(ex.getStatus()).body(
            new ApiErrorDTO(ex.getStatus().name(), ex.getMessage(), 0, List.of())
        );
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiErrorDTO> handleMissingFile(MissingServletRequestPartException ex) {
        return ResponseEntity.badRequest().body(new ApiErrorDTO(
            ImportException.Kode.FORMAT_FILE.name(),
            "File belum dipilih. Pilih file Excel (.xlsx) terlebih dahulu.",
            1,
            List.of()
        ));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorDTO> handleInvalidPayloadOrParam(Exception ex) {
        return ResponseEntity.badRequest().body(new ApiErrorDTO(
            HttpStatus.BAD_REQUEST.name(),
            "Format parameter atau isi permintaan tidak valid.",
            0,
            List.of()
        ));
    }
}
