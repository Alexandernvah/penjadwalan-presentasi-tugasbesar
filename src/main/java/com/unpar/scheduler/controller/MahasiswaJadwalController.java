package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.mahasiswa.MahasiswaJadwalResponseDTO;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.service.MahasiswaJadwalService;
import com.unpar.scheduler.service.MahasiswaResolver;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/mahasiswa/jadwal")
public class MahasiswaJadwalController {

    private final MahasiswaJadwalService mahasiswaJadwalService;
    private final MahasiswaResolver mahasiswaResolver;

    public MahasiswaJadwalController(
        MahasiswaJadwalService mahasiswaJadwalService,
        MahasiswaResolver mahasiswaResolver
    ) {
        this.mahasiswaJadwalService = mahasiswaJadwalService;
        this.mahasiswaResolver = mahasiswaResolver;
    }

    @GetMapping
    public ResponseEntity<MahasiswaJadwalResponseDTO> getJadwal(
        Authentication authentication,
        @RequestParam(name = "semester", required = false) String semester,
        @RequestParam(name = "tanggalMulai", required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggalMulai
    ) {
        Mahasiswa mahasiswa = mahasiswaResolver.resolve(authentication);
        return ResponseEntity.ok(mahasiswaJadwalService.getJadwal(mahasiswa, semester, tanggalMulai, LocalDate.now()));
    }
}
