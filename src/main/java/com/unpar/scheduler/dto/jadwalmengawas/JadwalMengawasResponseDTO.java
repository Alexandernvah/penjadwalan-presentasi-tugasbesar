package com.unpar.scheduler.dto.jadwalmengawas;

import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;

import java.util.List;

public record JadwalMengawasResponseDTO(
    String semesterLabel,
    String semesterCode,
    String selectedSemester,
    boolean isSemesterTerbaru,
    List<SemesterOptionDTO> semesterOptions,
    List<UjianMengawasItemDTO> myProctoringList,
    List<UjianMengawasItemDTO> semesterExams
) {
}
