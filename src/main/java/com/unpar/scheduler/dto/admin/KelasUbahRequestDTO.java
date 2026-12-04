package com.unpar.scheduler.dto.admin;

/**
 * Perubahan kelas: yang dapat diubah hanya kode kelas dan pemegang kelas.
 * Pemegang kelas kosong berarti dosen koordinator mata kuliah buka tersebut.
 */
public record KelasUbahRequestDTO(String kodeKelas, String nomorIndukPenanggungJawab) {
}
