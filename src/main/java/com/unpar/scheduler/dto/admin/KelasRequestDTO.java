package com.unpar.scheduler.dto.admin;

public record KelasRequestDTO(
    String semesterAkademik,
    String idMatkul,
    String nomorIndukKoordinator,
    String kodeKelas,
    String nomorIndukPenanggungJawab
) {
}
