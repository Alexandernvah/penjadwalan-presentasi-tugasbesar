package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Satu halaman daftar akun.
 */
public record AkunPageDTO(
    List<AkunItemDTO> akun,
    int halaman,
    int ukuran,
    long totalAkun,
    int totalHalaman
) {
}
