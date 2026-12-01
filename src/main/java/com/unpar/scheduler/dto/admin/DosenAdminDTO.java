package com.unpar.scheduler.dto.admin;

public record DosenAdminDTO(
    String nomorIndukDosen,
    String nama,
    String email,
    Integer idAkun,
    boolean aktif
) {
}
