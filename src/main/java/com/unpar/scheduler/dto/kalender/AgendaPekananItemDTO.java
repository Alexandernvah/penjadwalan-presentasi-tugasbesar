package com.unpar.scheduler.dto.kalender;

public record AgendaPekananItemDTO(
    String kategori,
    String subKategori,
    String tanggal,
    int hariKe,
    String jamMulai,
    String jamSelesai,
    String kodeMatkul,
    String namaMatkul,
    String keterangan,
    String ruangan,
    Integer idReferensi
) {
}
