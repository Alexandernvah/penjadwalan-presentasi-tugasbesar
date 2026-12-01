package com.unpar.scheduler.dto.admin;

/**
 * Hasil import yang berhasil disimpan.
 *
 * @param jenis kode jenis data (mis. "mahasiswa")
 * @param pesan notifikasi untuk admin ("Data Berhasil Disimpan")
 * @param totalBaris jumlah baris data yang diproses (tanpa header)
 * @param dibuat jumlah baris yang membuat data baru
 * @param diperbarui jumlah baris yang mengubah data yang sudah ada
 * @param tidakBerubah jumlah baris yang identik dengan data tersimpan (import ulang)
 * @param catatan informasi tambahan (mis. password awal akun baru), boleh null
 */
public record ImportResultDTO(
    String jenis,
    String pesan,
    int totalBaris,
    int dibuat,
    int diperbarui,
    int tidakBerubah,
    String catatan
) {
}
