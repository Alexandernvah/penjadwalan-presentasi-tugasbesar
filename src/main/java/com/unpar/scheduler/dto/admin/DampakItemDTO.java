package com.unpar.scheduler.dto.admin;

/**
 * Satu jenis data terkait beserta jumlahnya (untuk ringkasan dampak penghapusan).
 *
 * @param label nama jenis data terkait
 * @param jumlah banyaknya baris
 */
public record DampakItemDTO(String label, long jumlah) {
}
