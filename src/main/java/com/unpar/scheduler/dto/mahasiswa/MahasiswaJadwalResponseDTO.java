package com.unpar.scheduler.dto.mahasiswa;

import com.unpar.scheduler.dto.kalender.KalenderPekananDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;

import java.util.List;

public record MahasiswaJadwalResponseDTO(
    String namaMahasiswa,
    String npm,
    String semesterKode,
    String semesterAkademikLabel,
    boolean isSemesterTerbaru,
    List<SemesterOptionDTO> daftarSemester,
    KalenderPekananDTO kalenderPekanan,
    List<JadwalPresentasiMahasiswaDTO> daftarJadwal
) {
}
