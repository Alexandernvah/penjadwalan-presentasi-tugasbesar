package com.unpar.scheduler.dto.admin;

/**
 * Satu akun pengguna pada daftar pengelolaan akun. Hash password tidak pernah disertakan.
 *
 * @param identitas NPM (mahasiswa) atau nomor induk dosen; "-" untuk admin
 */
public record AkunItemDTO(
    Integer idAkun,
    String identitas,
    String nama,
    String email,
    String role,
    boolean aktif
) {
}
