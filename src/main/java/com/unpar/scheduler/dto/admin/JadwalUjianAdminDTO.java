package com.unpar.scheduler.dto.admin;

public record JadwalUjianAdminDTO(
    Integer idUjian,
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    String jenisUjian,
    String tanggal,
    String jamMulai,
    String jamSelesai,
    String ruangan
) {
}
