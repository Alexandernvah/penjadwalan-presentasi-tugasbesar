package com.unpar.scheduler.dto.admin;

public record JadwalUjianRequestDTO(
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String jenisUjian,
    String tanggal,
    String jamMulai,
    String jamSelesai,
    String ruangan
) {
}
