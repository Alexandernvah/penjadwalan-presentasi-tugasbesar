package com.unpar.scheduler.dto.admin;

public record KelasRequestDTO(
    String semesterAkademik,
    String idMatkul,
    String nomorIndukKoordinator,
    String kodeKelas,
    String nomorIndukPenanggungJawab,
    String namaMatkul,
    Integer sks
) {
    public KelasRequestDTO(
        String semesterAkademik,
        String idMatkul,
        String nomorIndukKoordinator,
        String kodeKelas,
        String nomorIndukPenanggungJawab
    ) {
        this(semesterAkademik, idMatkul, nomorIndukKoordinator, kodeKelas, nomorIndukPenanggungJawab, null, null);
    }
}
