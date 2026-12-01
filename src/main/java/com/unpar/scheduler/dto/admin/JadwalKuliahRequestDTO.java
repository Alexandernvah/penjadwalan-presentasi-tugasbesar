package com.unpar.scheduler.dto.admin;

public record JadwalKuliahRequestDTO(
    Integer idKelas,
    String nomorIndukPengajar,
    Integer hari,
    String jamMulai,
    String jamSelesai,
    String ruangan,
    String tipePertemuan
) {
}
