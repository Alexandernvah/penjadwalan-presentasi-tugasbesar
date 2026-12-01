package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.AkunItemDTO;
import com.unpar.scheduler.dto.admin.AkunPageDTO;
import com.unpar.scheduler.dto.admin.UpdateStatusAkunRequestDTO;
import com.unpar.scheduler.service.AdminAkunService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pengelolaan akun pengguna oleh Admin: daftar akun dan aktivasi/nonaktivasi (TC-AD.13).
 */
@RestController
@RequestMapping("/api/admin/akun")
public class AdminAkunController {

    private final AdminAkunService akunService;

    public AdminAkunController(AdminAkunService akunService) {
        this.akunService = akunService;
    }

    @GetMapping
    public AkunPageDTO daftar(@RequestParam(required = false) String role,
                              @RequestParam(required = false) String status,
                              @RequestParam(required = false) String q,
                              @RequestParam(defaultValue = "1") int halaman,
                              @RequestParam(defaultValue = "10") int ukuran) {
        return akunService.daftar(role, status, q, halaman, ukuran);
    }

    @PatchMapping("/{idAkun}/status")
    public AkunItemDTO ubahStatus(@PathVariable Integer idAkun,
                                  @RequestBody UpdateStatusAkunRequestDTO request) {
        return akunService.ubahStatus(idAkun, request.aktif());
    }
}
