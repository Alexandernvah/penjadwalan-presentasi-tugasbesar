package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.MahasiswaAdminDTO;
import com.unpar.scheduler.dto.admin.MahasiswaRequestDTO;
import com.unpar.scheduler.service.AdminMahasiswaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/mahasiswa")
public class AdminMahasiswaController {

    private final AdminMahasiswaService mahasiswaService;

    public AdminMahasiswaController(AdminMahasiswaService mahasiswaService) {
        this.mahasiswaService = mahasiswaService;
    }

    @PostMapping
    public ResponseEntity<MahasiswaAdminDTO> tambah(@RequestBody MahasiswaRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mahasiswaService.tambah(request));
    }

    @PutMapping("/{npm}")
    public ResponseEntity<MahasiswaAdminDTO> ubah(
        @PathVariable String npm,
        @RequestBody MahasiswaRequestDTO request
    ) {
        return ResponseEntity.ok(mahasiswaService.ubah(npm, request));
    }

    @DeleteMapping("/{npm}")
    public ResponseEntity<Void> hapus(@PathVariable String npm) {
        mahasiswaService.hapus(npm);
        return ResponseEntity.noContent().build();
    }
}
