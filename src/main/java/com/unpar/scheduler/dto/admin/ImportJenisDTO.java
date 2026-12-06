package com.unpar.scheduler.dto.admin;

import java.util.List;

public record ImportJenisDTO(
    String kode,
    String label,
    String deskripsi,
    String prasyarat,
    boolean memakaiSemester,
    List<ImportKolomDTO> kolom
) {
}
