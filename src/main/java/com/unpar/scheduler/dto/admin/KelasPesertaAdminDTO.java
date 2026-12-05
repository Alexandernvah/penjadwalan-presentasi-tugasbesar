package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Satu kelas beserta seluruh pesertanya (mahasiswa yang sudah memilih kelas ini pada input mata kuliah).
 *
 * @param namaPemegangKelas nama pemegang kelas; null bila belum ada
 * @param jumlahPeserta     sama dengan {@code peserta.size()}, disediakan agar UI tidak perlu menghitung ulang
 */
public record KelasPesertaAdminDTO(
    Integer idKelas,
    String idMatkul,
    String namaMatkul,
    String kodeKelas,
    String namaPemegangKelas,
    int jumlahPeserta,
    List<PesertaRingkasDTO> peserta
) {
}
