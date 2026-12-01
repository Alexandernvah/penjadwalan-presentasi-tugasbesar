package com.unpar.scheduler.dto.admin;

public record MahasiswaAdminDTO(
    String npm,
    String nama,
    String email,
    Integer idAkun,
    boolean aktif
) {
}
