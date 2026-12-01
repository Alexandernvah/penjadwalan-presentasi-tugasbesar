package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.service.excel.ImportJenis;

/**
 * Penghitung hasil import per baris: dibuat, diperbarui, atau tidak berubah.
 */
final class ImportCounter {

    static final String PESAN_BERHASIL = "Data Berhasil Disimpan";

    private int dibuat;
    private int diperbarui;
    private int tidakBerubah;

    void dibuat() {
        dibuat++;
    }

    void diperbarui() {
        diperbarui++;
    }

    void tidakBerubah() {
        tidakBerubah++;
    }

    int jumlahDibuat() {
        return dibuat;
    }

    ImportResultDTO hasil(ImportJenis jenis, int totalBaris, String catatan) {
        return new ImportResultDTO(jenis.getKode(), PESAN_BERHASIL, totalBaris, dibuat, diperbarui, tidakBerubah, catatan);
    }
}
