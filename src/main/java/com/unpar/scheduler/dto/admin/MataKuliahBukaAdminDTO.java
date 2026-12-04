package com.unpar.scheduler.dto.admin;

public record MataKuliahBukaAdminDTO(
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    Integer sks,
    String nomorIndukKoordinator,
    String namaKoordinator
) {
}
