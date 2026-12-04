package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.MataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.MataKuliahPenggunaanDTO;
import com.unpar.scheduler.dto.admin.MataKuliahRequestDTO;
import com.unpar.scheduler.service.AdminMataKuliahService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/mata-kuliah")
public class AdminMataKuliahController {

    private final AdminMataKuliahService mataKuliahService;

    public AdminMataKuliahController(AdminMataKuliahService mataKuliahService) {
        this.mataKuliahService = mataKuliahService;
    }

    @PostMapping
    public ResponseEntity<MataKuliahAdminDTO> tambah(@RequestBody MataKuliahRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mataKuliahService.tambah(request));
    }

    @GetMapping("/{idMatkul}/penggunaan")
    public ResponseEntity<MataKuliahPenggunaanDTO> penggunaan(@PathVariable String idMatkul) {
        return ResponseEntity.ok(mataKuliahService.penggunaan(idMatkul));
    }

    @PutMapping("/{idMatkul}")
    public ResponseEntity<MataKuliahAdminDTO> ubah(
        @PathVariable String idMatkul,
        @RequestBody MataKuliahRequestDTO request
    ) {
        return ResponseEntity.ok(mataKuliahService.ubah(idMatkul, request));
    }

    @DeleteMapping("/{idMatkul}")
    public ResponseEntity<Void> hapus(@PathVariable String idMatkul) {
        mataKuliahService.hapus(idMatkul);
        return ResponseEntity.noContent().build();
    }
}
