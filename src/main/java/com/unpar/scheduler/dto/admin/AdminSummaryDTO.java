package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Ringkasan jumlah data master dan kesiapan jadwal semester aktif untuk dashboard admin.
 */
public record AdminSummaryDTO(
    long totalDosen,
    long totalMahasiswa,
    long totalMataKuliah,
    long totalKelas,
    long totalJadwalKuliah,
    long totalJadwalUjian,
    List<String> semesterTersedia,
    String kodeSemesterAktif,
    String labelSemesterAktif,
    long kelasSemesterAktif,
    long kuliahSemesterAktif,
    long ujianSemesterAktif,
    String statusJadwalSemester
) {
}
