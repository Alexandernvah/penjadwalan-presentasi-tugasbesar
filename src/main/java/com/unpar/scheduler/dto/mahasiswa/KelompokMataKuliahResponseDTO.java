package com.unpar.scheduler.dto.mahasiswa;

import java.util.List;

public record KelompokMataKuliahResponseDTO(
    String namaMahasiswa,
    String npm,
    String semesterTerbaru,
    String semesterLabel,
    List<KelasDiambilItemDTO> daftarKelasDiambil
) {
}
