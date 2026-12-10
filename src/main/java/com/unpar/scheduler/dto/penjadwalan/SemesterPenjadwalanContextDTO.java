package com.unpar.scheduler.dto.penjadwalan;

import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;

import java.util.List;

public record SemesterPenjadwalanContextDTO(
    String semesterKode,
    String semesterLabel,
    String semesterTerbaruKode,
    boolean isSemesterTerbaru,
    boolean readOnly,
    List<SemesterOptionDTO> daftarSemester
) {
}
