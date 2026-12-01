package com.unpar.scheduler.service.excel;

import com.unpar.scheduler.dto.admin.ImportErrorDTO;
import com.unpar.scheduler.exception.ImportException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pengumpul kesalahan validasi. Seluruh baris divalidasi lebih dulu supaya admin
 * menerima daftar lengkap kesalahan sekaligus; rincian dibatasi {@link #MAKS_RINCIAN}
 * agar respons tetap ringan, sedangkan jumlah totalnya tetap dicatat.
 */
public final class ImportErrors {

    public static final int MAKS_RINCIAN = 100;

    private final List<ImportErrorDTO> rincian = new ArrayList<>();
    private int total;

    public void add(int baris, String kolom, String pesan) {
        total++;
        if (rincian.size() < MAKS_RINCIAN) {
            rincian.add(new ImportErrorDTO(baris, kolom, pesan));
        }
    }

    public boolean hasErrors() {
        return total > 0;
    }

    public int total() {
        return total;
    }

    /** Seperti {@link #throwIfAny()} tetapi dengan pesan untuk form Edit. */
    public void throwIfAnyEdit() {
        if (total > 0) {
            List<ImportErrorDTO> terurut = new ArrayList<>(rincian);
            throw ImportException.editTidakValid(total, terurut);
        }
    }

    /** Melempar {@link ImportException} (transaksi di-rollback) bila ada kesalahan. */
    public void throwIfAny() {
        if (total > 0) {
            List<ImportErrorDTO> terurut = new ArrayList<>(rincian);
            terurut.sort(Comparator.comparing(ImportErrorDTO::baris));
            throw ImportException.dataTidakValid(total, terurut);
        }
    }
}
