package com.unpar.scheduler.controller;

import com.unpar.scheduler.dto.admin.AdminSummaryDTO;
import com.unpar.scheduler.dto.admin.AksiHasilDTO;
import com.unpar.scheduler.dto.admin.DampakDTO;
import com.unpar.scheduler.dto.admin.MasterDataPageDTO;
import com.unpar.scheduler.service.AdminDataMutasiService;
import com.unpar.scheduler.service.AdminMasterDataService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Tampilan data master perkuliahan yang telah diimport beserta aksi Edit dan Hapus (Admin).
 */
@RestController
@RequestMapping("/api/admin/master-data")
public class AdminMasterDataController {

    private final AdminMasterDataService masterDataService;
    private final AdminDataMutasiService mutasiService;

    public AdminMasterDataController(AdminMasterDataService masterDataService,
                                     AdminDataMutasiService mutasiService) {
        this.masterDataService = masterDataService;
        this.mutasiService = mutasiService;
    }

    @GetMapping("/ringkasan")
    public AdminSummaryDTO ringkasan() {
        return masterDataService.ringkasan();
    }

    @GetMapping("/{jenis}")
    public MasterDataPageDTO daftar(@PathVariable String jenis,
                                    @RequestParam(required = false) String semester,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "1") int halaman,
                                    @RequestParam(defaultValue = "10") int ukuran) {
        return masterDataService.daftar(jenis, semester, q, halaman, ukuran);
    }

    /** Ringkasan dampak sebelum data dihapus (data terkait yang ikut terhapus / alasan diblokir). */
    @GetMapping("/{jenis}/{id}/dampak")
    public DampakDTO dampak(@PathVariable String jenis, @PathVariable String id) {
        return mutasiService.dampak(jenis, id);
    }

    /** Mengubah satu data; hanya kolom yang boleh diedit per jenis yang dibaca dari body. */
    @PutMapping("/{jenis}/{id}")
    public AksiHasilDTO ubah(@PathVariable String jenis, @PathVariable String id,
                             @RequestBody Map<String, Object> isian) {
        return mutasiService.ubah(jenis, id, isian);
    }

    @DeleteMapping("/{jenis}/{id}")
    public AksiHasilDTO hapus(@PathVariable String jenis, @PathVariable String id) {
        return mutasiService.hapus(jenis, id);
    }
}
