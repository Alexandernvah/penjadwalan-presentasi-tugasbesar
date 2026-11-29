package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Bentuk respons error untuk seluruh endpoint admin. Field {@code message}
 * sengaja dipakai agar kompatibel dengan klien {@code api.js}.
 *
 * @param kode kode kategori error, mis. FORMAT_FILE, DATA_TIDAK_VALID, TIDAK_ADA_DATA
 * @param message pesan utama untuk ditampilkan
 * @param totalError jumlah seluruh kesalahan (bisa lebih besar dari daftar {@code errors})
 * @param errors rincian kesalahan per baris/kolom (dibatasi jumlahnya)
 */
public record ApiErrorDTO(
    String kode,
    String message,
    int totalError,
    List<ImportErrorDTO> errors
) {
}
