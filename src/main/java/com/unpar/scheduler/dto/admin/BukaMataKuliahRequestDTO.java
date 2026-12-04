package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Permintaan membuka sebuah mata kuliah master pada satu semester beserta sejumlah kelasnya.
 *
 * <p>{@code pemegangKelas} berisi satu elemen per kelas yang akan dibuka (urutan = kelas A, B, C, ...).
 * Elemen kosong/null berarti pemegang kelas diisi dosen koordinator.
 */
public record BukaMataKuliahRequestDTO(
    String semesterAkademik,
    String idMatkul,
    String nomorIndukKoordinator,
    List<String> pemegangKelas
) {
}
