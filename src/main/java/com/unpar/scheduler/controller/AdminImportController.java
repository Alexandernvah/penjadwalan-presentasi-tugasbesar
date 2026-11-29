package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.ImportJenisDTO;
import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.service.AdminImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * UC-04 Import Data Master Perkuliahan (Admin).
 */
@RestController
@RequestMapping("/api/admin/import")
public class AdminImportController {

    private static final MediaType XLSX =
        MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AdminImportService importService;

    public AdminImportController(AdminImportService importService) {
        this.importService = importService;
    }

    /** Daftar jenis data beserta definisi kolom (dipakai UI untuk tab, petunjuk, dan template). */
    @GetMapping("/jenis")
    public List<ImportJenisDTO> daftarJenis() {
        return importService.daftarJenis();
    }

    /** Unduh template Excel (hanya header) untuk satu jenis data. */
    @GetMapping("/{jenis}/template")
    public ResponseEntity<byte[]> unduhTemplate(@PathVariable String jenis) {
        byte[] isi = importService.buatTemplate(jenis);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("template-" + jenis + ".xlsx").build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .contentType(XLSX)
            .contentLength(isi.length)
            .body(isi);
    }

    /** Unggah berkas Excel; seluruh isi tersimpan atau tidak sama sekali. */
    @PostMapping(value = "/{jenis}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultDTO importData(@PathVariable String jenis,
                                      @RequestPart("file") MultipartFile file) {
        return importService.importData(jenis, file);
    }
}
