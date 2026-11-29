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
 *   <li>Penyimpanan bersifat upsert berdasarkan kunci alami sehingga import ulang berkas
 *       yang sama tidak menghasilkan data ganda.</li>
 * </ol>
 * Dipanggil di dalam satu transaksi milik {@code AdminImportService}.
 */
public interface ImportHandler {

    ImportJenis jenis();

    ImportResultDTO proses(List<ImportRow> baris);
}
