package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Ringkasan jumlah data master untuk kartu statistik dashboard admin.
 */
public record AdminSummaryDTO(
    long totalDosen,
    long totalMahasiswa,
    long totalMataKuliah,
    long totalKelas,
    long totalJadwalKuliah,
    long totalJadwalUjian,
    List<String> semesterTersedia
) {
}
