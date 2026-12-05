package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Pilihan mata kuliah dan kelas seorang mahasiswa pada satu semester.
 *
 * @param sudahMengisi          true bila mahasiswa sudah menyimpan pilihannya (pilihan terkunci bagi mahasiswa)
 * @param jumlahKelompok        banyak kelompok tugas besar yang diikuti pada semester ini
 * @param adaPresentasiTerjadwal true bila salah satu kelompoknya sudah punya jadwal presentasi (reset ditolak)
 */
public record MahasiswaPilihanAdminDTO(
    String npm,
    String nama,
    boolean sudahMengisi,
    int jumlahKelas,
    int jumlahSks,
    int jumlahKelompok,
    boolean adaPresentasiTerjadwal,
    List<PilihanKelasAdminDTO> pilihan
) {
}
