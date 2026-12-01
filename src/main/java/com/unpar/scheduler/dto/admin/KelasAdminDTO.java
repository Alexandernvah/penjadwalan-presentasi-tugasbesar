package com.unpar.scheduler.dto.admin;

public record KelasAdminDTO(
    Integer idKelas,
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    Integer sks,
    String kodeKelas,
    String nomorIndukKoordinator,
    String namaKoordinator,
    String nomorIndukPenanggungJawab,
    String namaPenanggungJawab
) {
}
