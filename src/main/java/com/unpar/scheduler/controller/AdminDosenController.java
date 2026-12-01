package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.DosenAdminDTO;
import com.unpar.scheduler.dto.admin.DosenRequestDTO;
import com.unpar.scheduler.service.AdminDosenService;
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
@RequestMapping("/api/admin/dosen")
public class AdminDosenController {

    private final AdminDosenService dosenService;

    public AdminDosenController(AdminDosenService dosenService) {
        this.dosenService = dosenService;
    }

    @PostMapping
    public ResponseEntity<DosenAdminDTO> tambah(@RequestBody DosenRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dosenService.tambah(request));
    }

    @PutMapping("/{nomorIndukDosen}")
    public ResponseEntity<DosenAdminDTO> ubah(
        @PathVariable String nomorIndukDosen,
        @RequestBody DosenRequestDTO request
    ) {
        return ResponseEntity.ok(dosenService.ubah(nomorIndukDosen, request));
    }

    @DeleteMapping("/{nomorIndukDosen}")
    public ResponseEntity<Void> hapus(@PathVariable String nomorIndukDosen) {
        dosenService.hapus(nomorIndukDosen);
        return ResponseEntity.noContent().build();
    }
}
