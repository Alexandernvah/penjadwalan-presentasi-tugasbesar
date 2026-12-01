package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Satu jenis data master yang dapat diimport lewat Excel beserta format kolomnya.
 */
public record ImportJenisDTO(
    String kode,
    String label,
    String deskripsi,
    String prasyarat,
    boolean memakaiSemester,
    List<ImportKolomDTO> kolom
) {
}
