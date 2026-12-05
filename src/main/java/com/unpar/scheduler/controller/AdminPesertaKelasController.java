package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.KelasPesertaAdminDTO;
import com.unpar.scheduler.dto.admin.PesertaMahasiswaPageDTO;
import com.unpar.scheduler.dto.admin.ResetPilihanResultDTO;
import com.unpar.scheduler.service.AdminPesertaKelasService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Peserta kelas (Admin): daftar peserta per kelas, pilihan kelas per mahasiswa, dan reset pilihan seorang mahasiswa.
 */
@RestController
@RequestMapping("/api/admin/peserta-kelas")
public class AdminPesertaKelasController {

    private final AdminPesertaKelasService pesertaKelasService;

    public AdminPesertaKelasController(AdminPesertaKelasService pesertaKelasService) {
        this.pesertaKelasService = pesertaKelasService;
    }

    @GetMapping("/kelas")
    public List<KelasPesertaAdminDTO> perKelas(@RequestParam(required = false) String semester) {
        return pesertaKelasService.daftarPerKelas(semester);
    }

    @GetMapping("/mahasiswa")
    public PesertaMahasiswaPageDTO perMahasiswa(
        @RequestParam(required = false) String semester,
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") int halaman,
        @RequestParam(defaultValue = "10") int ukuran
    ) {
        return pesertaKelasService.daftarPerMahasiswa(semester, q, status, halaman, ukuran);
    }

    @DeleteMapping("/mahasiswa/{npm}")
    public ResponseEntity<ResetPilihanResultDTO> reset(
        @PathVariable String npm,
        @RequestParam(required = false) String semester,
        @RequestParam(defaultValue = "false") boolean keluarkanDariKelompok
    ) {
        return ResponseEntity.ok(pesertaKelasService.reset(npm, semester, keluarkanDariKelompok));
    }
}
