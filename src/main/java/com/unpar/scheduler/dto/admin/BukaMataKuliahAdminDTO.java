package com.unpar.scheduler.dto.admin;

import java.util.List;

public record BukaMataKuliahAdminDTO(
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    String nomorIndukKoordinator,
    String namaKoordinator,
    boolean mataKuliahBukaBaru,
    List<KelasAdminDTO> kelas
) {
}
