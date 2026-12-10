package com.unpar.scheduler.controller;

import com.unpar.scheduler.config.AuthenticatedUserHelper;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalPribadiDosenResponseDTO;
import com.unpar.scheduler.service.JadwalPribadiDosenService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dosen/jadwal-pribadi")
public class JadwalPribadiDosenController {

    private final JadwalPribadiDosenService jadwalPribadiDosenService;

    public JadwalPribadiDosenController(JadwalPribadiDosenService jadwalPribadiDosenService) {
        this.jadwalPribadiDosenService = jadwalPribadiDosenService;
    }

    @GetMapping
    public ResponseEntity<JadwalPribadiDosenResponseDTO> getJadwalPribadi(
        @RequestParam(name = "semester", required = false) String semester,
        @RequestParam(name = "tanggalMulai", required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalMulai
    ) {
        String resolvedDosenId = AuthenticatedUserHelper.resolveDosenNidn();
        return ResponseEntity.ok(jadwalPribadiDosenService.getJadwalPribadi(resolvedDosenId, semester, tanggalMulai));
    }
}
