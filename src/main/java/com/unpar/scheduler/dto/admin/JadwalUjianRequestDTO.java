package com.unpar.scheduler.dto.admin;

public record JadwalUjianRequestDTO(
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String jenisUjian,
    String tanggal,
    String jamMulai,
    String jamSelesai,
    String ruangan,
    String pengawas1,
    String pengawas2,
    String pengawas3
) {
    public JadwalUjianRequestDTO(
        Integer idMatkulBuka,
        String semesterAkademik,
        String idMatkul,
        String jenisUjian,
        String tanggal,
        String jamMulai,
        String jamSelesai,
        String ruangan
    ) {
        this(idMatkulBuka, semesterAkademik, idMatkul, jenisUjian, tanggal, jamMulai, jamSelesai, ruangan, null, null, null);
    }
}
