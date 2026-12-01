package com.unpar.scheduler.dto.admin;

/**
 * Satu temuan kesalahan pada berkas import.
 *
 * @param baris nomor baris pada Excel (1 = baris header); 0 jika kesalahan bersifat umum
 * @param kolom nama kolom template yang bermasalah (boleh null)
 * @param pesan penjelasan kesalahan yang dapat dibaca admin
 */
public record ImportErrorDTO(
    Integer baris,
    String kolom,
    String pesan
) {
}
