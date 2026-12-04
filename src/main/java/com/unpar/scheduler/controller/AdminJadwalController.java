package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.JadwalKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.JadwalMatriksAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianRequestDTO;
import com.unpar.scheduler.dto.admin.BukaMataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.BukaMataKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.KelasAdminDTO;
import com.unpar.scheduler.dto.admin.KelasRequestDTO;
import com.unpar.scheduler.dto.admin.KelasUbahRequestDTO;
import com.unpar.scheduler.dto.admin.MataKuliahBukaAdminDTO;
import com.unpar.scheduler.dto.admin.UbahMataKuliahBukaRequestDTO;
import com.unpar.scheduler.service.AdminJadwalService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin")
public class AdminJadwalController {

    private final AdminJadwalService jadwalService;

    public AdminJadwalController(AdminJadwalService jadwalService) {
        this.jadwalService = jadwalService;
    }

    @PostMapping("/kelas")
    public ResponseEntity<KelasAdminDTO> tambahKelas(@RequestBody KelasRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jadwalService.tambahKelas(request));
    }

    @PutMapping("/kelas/{idKelas}")
    public ResponseEntity<KelasAdminDTO> ubahKelas(
        @PathVariable Integer idKelas,
        @RequestBody KelasUbahRequestDTO request
    ) {
        return ResponseEntity.ok(jadwalService.ubahKelas(idKelas, request));
    }

    @DeleteMapping("/kelas/{idKelas}")
    public ResponseEntity<Void> hapusKelas(@PathVariable Integer idKelas) {
        jadwalService.hapusKelas(idKelas);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mata-kuliah-buka")
    public ResponseEntity<BukaMataKuliahAdminDTO> bukaMataKuliah(@RequestBody BukaMataKuliahRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jadwalService.bukaMataKuliah(request));
    }

    @PutMapping("/mata-kuliah-buka/{idMatkulBuka}")
    public ResponseEntity<MataKuliahBukaAdminDTO> ubahMataKuliahBuka(
        @PathVariable Integer idMatkulBuka,
        @RequestBody UbahMataKuliahBukaRequestDTO request
    ) {
        return ResponseEntity.ok(jadwalService.ubahMataKuliahBuka(idMatkulBuka, request));
    }

    @DeleteMapping("/mata-kuliah-buka/{idMatkulBuka}")
    public ResponseEntity<Void> hapusMataKuliahBuka(@PathVariable Integer idMatkulBuka) {
        jadwalService.hapusMataKuliahBuka(idMatkulBuka);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/jadwal-kuliah")
    public ResponseEntity<JadwalKuliahAdminDTO> tambahJadwalKuliah(@RequestBody JadwalKuliahRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jadwalService.tambahJadwalKuliah(request));
    }

    @PutMapping("/jadwal-kuliah/{idKuliah}")
    public ResponseEntity<JadwalKuliahAdminDTO> ubahJadwalKuliah(
        @PathVariable Integer idKuliah,
        @RequestBody JadwalKuliahRequestDTO request
    ) {
        return ResponseEntity.ok(jadwalService.ubahJadwalKuliah(idKuliah, request));
    }

    @DeleteMapping("/jadwal-kuliah/{idKuliah}")
    public ResponseEntity<Void> hapusJadwalKuliah(@PathVariable Integer idKuliah) {
        jadwalService.hapusJadwalKuliah(idKuliah);
        return ResponseEntity.noContent().build();
    }

    @PostMapping({"/jadwal-ujian", "/ujian"})
    public ResponseEntity<JadwalUjianAdminDTO> tambahJadwalUjian(@RequestBody JadwalUjianRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jadwalService.tambahJadwalUjian(request));
    }

    @PutMapping({"/jadwal-ujian/{idUjian}", "/ujian/{idUjian}"})
    public ResponseEntity<JadwalUjianAdminDTO> ubahJadwalUjian(
        @PathVariable Integer idUjian,
        @RequestBody JadwalUjianRequestDTO request
    ) {
        return ResponseEntity.ok(jadwalService.ubahJadwalUjian(idUjian, request));
    }

    @DeleteMapping({"/jadwal-ujian/{idUjian}", "/ujian/{idUjian}"})
    public ResponseEntity<Void> hapusJadwalUjian(@PathVariable Integer idUjian) {
        jadwalService.hapusJadwalUjian(idUjian);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/jadwal/matriks")
    public JadwalMatriksAdminDTO matriks(
        @RequestParam(required = false) String semester,
        @RequestParam(defaultValue = "KULIAH") String jenis,
        @RequestParam(required = false) Integer hari,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tanggal
    ) {
        return jadwalService.matriks(semester, jenis, hari, tanggal);
    }
}
