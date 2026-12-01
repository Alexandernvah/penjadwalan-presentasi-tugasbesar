package com.unpar.scheduler.dto.admin;

public record SlotMatriksAdminDTO(
    Integer id,
    String kodeMatkul,
    String namaMatkul,
    String kodeKelas,
    String namaPengajar,
    Short hari,
    String tanggal,
    String jamMulai,
    String jamSelesai,
    String ruangan,
    String tipePertemuan,
    String jenisUjian
) {
}
