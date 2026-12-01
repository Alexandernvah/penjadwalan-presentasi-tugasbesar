package com.unpar.scheduler.dto.admin;

import java.util.List;
import java.util.Map;

/**
 * Satu halaman daftar data master yang tersimpan di database.
 *
 * @param jenis kode jenis data
 * @param kolom urutan kolom yang ditampilkan
 * @param baris isi baris; kunci map = nama kolom
 * @param halaman nomor halaman (mulai 1)
 * @param ukuran jumlah baris per halaman
 * @param totalBaris jumlah seluruh baris hasil filter
 * @param totalHalaman jumlah halaman
 */
public record MasterDataPageDTO(
    String jenis,
    List<String> kolom,
    List<Map<String, Object>> baris,
    int halaman,
    int ukuran,
    long totalBaris,
    int totalHalaman
) {
}
