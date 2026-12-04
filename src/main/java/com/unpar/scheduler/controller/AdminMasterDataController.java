package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.AdminSummaryDTO;
import com.unpar.scheduler.dto.admin.MasterDataPageDTO;
import com.unpar.scheduler.service.AdminMasterDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tampilan data master perkuliahan yang telah diimport (Admin).
 */
@RestController
@RequestMapping("/api/admin/master-data")
public class AdminMasterDataController {

    private final AdminMasterDataService masterDataService;

    public AdminMasterDataController(AdminMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    @GetMapping("/ringkasan")
    public AdminSummaryDTO ringkasan() {
        return masterDataService.ringkasan();
    }

    @GetMapping("/{jenis}")
    public MasterDataPageDTO daftar(@PathVariable String jenis,
                                    @RequestParam(required = false) String semester,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) String penggunaan,
                                    @RequestParam(defaultValue = "1") int halaman,
                                    @RequestParam(defaultValue = "10") int ukuran) {
        return masterDataService.daftar(jenis, semester, q, halaman, ukuran, penggunaan);
    }
}
