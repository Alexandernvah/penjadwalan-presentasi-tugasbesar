package com.unpar.scheduler.dto.admin;

public record JadwalKuliahAdminDTO(
    Integer idKuliah,
    Integer idKelas,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    String kodeKelas,
    String nomorIndukPengajar,
    String namaPengajar,
    short hari,
    String jamMulai,
    String jamSelesai,
    String ruangan,
    String tipePertemuan
) {
}
