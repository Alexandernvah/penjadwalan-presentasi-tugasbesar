package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.dashboard.DosenDashboardSummaryDTO;
import com.unpar.scheduler.dto.dashboard.MataKuliahAjarItemDTO;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DosenDashboardServiceTest {

    private static final String NIDN = "1975031501";

    @Mock
    private DosenRepository dosenRepository;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private KuliahRepository kuliahRepository;

    private DosenDashboardService service;

    @BeforeEach
    void setUp() {
        service = new DosenDashboardService(dosenRepository, kelasRepository, kuliahRepository);
    }

    private Dosen dosen;
    private Kelas kelas;

    private void buatKelas(String semester) {
        Akun akun = new Akun();
        akun.setEmail("budi.santoso@unpar.ac.id");
        dosen = new Dosen(NIDN, "Dr. Budi Santoso", akun);
        MataKuliah mk = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        MataKuliahBuka mkb = new MataKuliahBuka(10, mk, semester, dosen);
        kelas = new Kelas(102, mkb, "B", dosen);
    }

    @Test
    void formatSemesterLabelConvertsCodesAndPreservesText() {
        assertEquals("Semester Ganjil 2025/2026", DosenDashboardService.formatSemesterLabel("25261"));
        assertEquals("Semester Ganjil 2026/2027", DosenDashboardService.formatSemesterLabel("26271"));
        assertEquals("Semester Genap 2025/2026", DosenDashboardService.formatSemesterLabel("25262"));
        assertEquals("Semester Genap 2026/2027", DosenDashboardService.formatSemesterLabel("26272"));
        assertEquals("Semester Pendek 2025/2026", DosenDashboardService.formatSemesterLabel("25263"));
        assertEquals("Semester Ganjil 2026/2027", DosenDashboardService.formatSemesterLabel("Semester Ganjil 2026/2027"));
        assertEquals("Semester Belum Tersedia", DosenDashboardService.formatSemesterLabel(null));
    }

    @Test
    void dashboardUsesLatestSemesterOverallAndLecturerClasses() {
        buatKelas("26271");
        Kuliah kuliah = new Kuliah(1, kelas, dosen, (short) 1, LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9013", "KULIAH");

        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosen));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("26271"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "26271")).thenReturn(List.of(kelas));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(List.of(kuliah));

        DosenDashboardSummaryDTO summary = service.getDashboardSummary(NIDN);

        assertEquals("Dr. Budi Santoso", summary.namaDosen());
        assertEquals("budi.santoso@unpar.ac.id", summary.email());
        assertEquals("Semester Ganjil 2026/2027", summary.semesterAktif());
        assertEquals(1, summary.mataKuliahAjar().size());
        MataKuliahAjarItemDTO item = summary.mataKuliahAjar().get(0);
        assertEquals("Ruang 9013", item.ruangan());
        assertEquals(LocalTime.of(13, 0), item.jamMulai());
    }

    @Test
    void classWithoutOwnLecturesShowsTheClassSchedule() {
        buatKelas("26271");
        Dosen pengajar = new Dosen("1980010101", "Dr. Hendra", new Akun());
        Kuliah kuliahKelas = new Kuliah(2, kelas, pengajar, (short) 2, LocalTime.of(9, 0), LocalTime.of(11, 0), "Ruang 9121", "KULIAH");

        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosen));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("26271"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "26271")).thenReturn(List.of(kelas));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(List.of());
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(List.of(kuliahKelas));

        MataKuliahAjarItemDTO item = service.getDashboardSummary(NIDN).mataKuliahAjar().get(0);

        assertEquals("Ruang 9121", item.ruangan());
        assertEquals((short) 2, item.hari());
    }

    @Test
    void classWithoutAnyScheduleKeepsEmptyRoomAndTime() {
        buatKelas("26271");

        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosen));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("26271"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "26271")).thenReturn(List.of(kelas));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(List.of());
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(List.of());

        MataKuliahAjarItemDTO item = service.getDashboardSummary(NIDN).mataKuliahAjar().get(0);

        assertEquals(102, item.idKelas());
        assertNull(item.ruangan());
        assertNull(item.hari());
        assertNull(item.jamMulai());
        assertNull(item.jamSelesai());
    }

    @Test
    void noSemesterYieldsEmptyListInsteadOfSampleData() {
        buatKelas("26271");
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosen));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.empty());

        DosenDashboardSummaryDTO summary = service.getDashboardSummary(NIDN);

        assertEquals("Semester Belum Tersedia", summary.semesterAktif());
        assertTrue(summary.mataKuliahAjar().isEmpty());
    }

    @Test
    void unknownLecturerIsNotFoundInsteadOfDefaultIdentity() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.empty());

        DosenException ex = assertThrows(DosenException.class, () -> service.getDashboardSummary(NIDN));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void blankNidnIsRejectedWithoutTouchingTheDatabase() {
        DosenException blank = assertThrows(DosenException.class, () -> service.getDashboardSummary("  "));
        DosenException missing = assertThrows(DosenException.class, () -> service.getDashboardSummary(null));

        assertEquals(HttpStatus.BAD_REQUEST, blank.getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatus());
        verifyNoInteractions(dosenRepository, kelasRepository, kuliahRepository);
    }
}
