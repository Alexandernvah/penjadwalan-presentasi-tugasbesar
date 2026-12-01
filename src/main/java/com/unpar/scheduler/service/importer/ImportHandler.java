package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;

import java.util.List;

/**
 * Strategi import untuk satu {@link ImportJenis}. Kontrak:
 * <ol>
 *   <li>Seluruh baris divalidasi lebih dulu (format, kewajiban isi, duplikat dalam file,
 *       keterkaitan dengan data yang sudah ada). Bila ada kesalahan, dilempar
 *       {@link com.unpar.scheduler.exception.ImportException} dan tidak ada yang disimpan.</li>
 *   <li>Import hanya MENAMBAH data. ID/kunci alami harus baru: baris yang kuncinya sudah ada
 *       dan isinya identik dilewati (import ulang berkas yang sama tidak menghasilkan data ganda),
 *       sedangkan baris yang kuncinya sudah ada dengan isi berbeda ditolak. Mengubah data yang
 *       sudah ada dilakukan lewat fitur Edit.</li>
 * </ol>
 * Dipanggil di dalam satu transaksi milik {@code AdminImportService}.
 */
public interface ImportHandler {

    /** Saran yang ditambahkan pada pesan kesalahan "ID sudah terdaftar dengan data berbeda". */
    String SARAN_ID_BARU = "ID pada file import harus baru. Untuk mengubah data yang sudah ada, "
        + "gunakan tombol Edit pada tabel Data Tersimpan.";

    ImportJenis jenis();

    ImportResultDTO proses(List<ImportRow> baris);
}
