package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Satu halaman daftar mahasiswa beserta pilihan kelasnya, ditambah ringkasan untuk semester yang sama.
 *
 * @param totalMahasiswa seluruh mahasiswa terdaftar (tanpa filter)
 * @param sudahMengisi   banyak mahasiswa yang sudah memilih kelas pada semester ini (tanpa filter)
 */
public record PesertaMahasiswaPageDTO(
    List<MahasiswaPilihanAdminDTO> baris,
    int halaman,
    int ukuran,
    long totalBaris,
    int totalHalaman,
    long totalMahasiswa,
    long sudahMengisi
) {
}
