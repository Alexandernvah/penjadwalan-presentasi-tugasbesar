package com.unpar.scheduler.dto.admin;

public record DosenRequestDTO(
    String nomorIndukDosen,
    String nama,
    String email,
    String password,
    Boolean aktif
) {
}
