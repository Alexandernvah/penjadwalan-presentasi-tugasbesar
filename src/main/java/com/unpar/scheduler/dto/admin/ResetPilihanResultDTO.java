package com.unpar.scheduler.dto.admin;

/** Hasil reset pilihan mata kuliah seorang mahasiswa pada satu semester. */
public record ResetPilihanResultDTO(
    String npm,
    String nama,
    String semesterAkademik,
    int jumlahKelasDihapus,
    int jumlahKelompokDikeluarkan
) {
}
