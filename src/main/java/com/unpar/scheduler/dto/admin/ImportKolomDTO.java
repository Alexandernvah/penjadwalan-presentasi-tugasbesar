package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Deskripsi satu kolom template Excel.
 */
public record ImportKolomDTO(
    String nama,
    String tipe,
    boolean wajib,
    String keterangan,
    String contoh,
    List<String> pilihan
) {
}
