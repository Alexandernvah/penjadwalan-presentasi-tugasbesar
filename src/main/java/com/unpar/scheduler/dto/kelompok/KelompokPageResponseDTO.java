package com.unpar.scheduler.dto.kelompok;

import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;

import java.util.List;

public record KelompokPageResponseDTO(
    List<SemesterOptionDTO> semesterOptions,
    String selectedSemester,
    boolean isSemesterTerbaru,
    List<KelasOptionKelompokDTO> kelasList,
    Integer selectedKelasId,
    List<KelompokDetailDTO> kelompokList
) {
}
