package com.unpar.scheduler.dto.admin;

public record ResetPilihanResultDTO(
    String npm,
    String nama,
    String semesterAkademik,
    int jumlahKelasDihapus,
    int jumlahKelompokDikeluarkan
) {
}
