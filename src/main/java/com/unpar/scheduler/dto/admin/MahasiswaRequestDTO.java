package com.unpar.scheduler.dto.admin;

public record MahasiswaRequestDTO(
    String npm,
    String nama,
    String email,
    String password,
    Boolean aktif
) {
}
