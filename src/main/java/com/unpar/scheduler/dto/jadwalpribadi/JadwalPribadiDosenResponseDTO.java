package com.unpar.scheduler.dto.jadwalpribadi;

import com.unpar.scheduler.dto.kalender.KalenderPekananDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;

import java.util.List;

public record JadwalPribadiDosenResponseDTO(
    String semesterKode,
    String semesterAktif,
    boolean isSemesterTerbaru,
    List<SemesterOptionDTO> daftarSemester,
    KalenderPekananDTO kalenderPekanan,
    List<JadwalRutinItemDTO> jadwalRutin,
    List<JadwalUjianItemDTO> jadwalUjian,
    List<JadwalPresentasiItemDTO> jadwalPresentasi
) {
}
