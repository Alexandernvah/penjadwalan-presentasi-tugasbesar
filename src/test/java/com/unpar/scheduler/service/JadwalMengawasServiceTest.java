package com.unpar.scheduler.service;

import com.unpar.scheduler.config.AuthenticatedUserPrincipal;
import com.unpar.scheduler.controller.JadwalMengawasController;
import com.unpar.scheduler.dto.jadwalmengawas.JadwalMengawasActionResponseDTO;
import com.unpar.scheduler.dto.jadwalmengawas.JadwalMengawasResponseDTO;
import com.unpar.scheduler.dto.jadwalmengawas.PilihMengawasRequestDTO;
import com.unpar.scheduler.dto.jadwalmengawas.UjianMengawasItemDTO;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.PengawasUjianId;
import com.unpar.scheduler.model.entity.Presentasi;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import com.unpar.scheduler.repository.UjianRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JadwalMengawasServiceTest {

    private static final String NIDN_BUDI = "1975031501";
    private static final String NIDN_WIDODO = "1978042002";
    private static final String NIDN_YUNI = "1982091203";
    private static final String SEMESTER = "26271";
    private static final String OLD_SEMESTER = "25262";

    @Mock
    private DosenRepository dosenRepository;
    @Mock
    private UjianRepository ujianRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private MataKuliahBukaRepository mataKuliahBukaRepository;
    @Mock
    private PresentasiRepository presentasiRepository;

    private JadwalMengawasService service;
    private JadwalMengawasController controller;

    private Dosen dosenBudi;
    private Dosen dosenWidodo;
    private Dosen dosenYuni;

    private MataKuliah mkAsd;
    private MataKuliah mkJarkom;
    private MataKuliah mkPbo;
    private MataKuliah mkRpl;

    private MataKuliahBuka mkbAsd;
    private MataKuliahBuka mkbJarkom;
    private MataKuliahBuka mkbPbo;
    private MataKuliahBuka mkbRpl;

    private Kelas kelasAsd;

    private Ujian ujianAsdUts;
    private Ujian ujianAsdLabUas;
    private Ujian ujianJarkomUts;
    private Ujian ujianPboUtsConflict;
    private Ujian ujianRplUasFree;

    private void loginSebagaiDosen(String nidn) {
        AuthenticatedUserPrincipal principal = new AuthenticatedUserPrincipal(nidn, nidn, "Dosen " + nidn, null, "DOSEN");
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void setUp() {
        service = new JadwalMengawasService(
            dosenRepository,
            ujianRepository,
            pengawasUjianRepository,
            kelasRepository,
            mataKuliahBukaRepository,
            presentasiRepository
        );
        controller = new JadwalMengawasController(service);

        dosenBudi = new Dosen(NIDN_BUDI, "Dr. Budi Santoso", new Akun());
        dosenWidodo = new Dosen(NIDN_WIDODO, "Ir. Widodo Pratama, M.T.", new Akun());
        dosenYuni = new Dosen(NIDN_YUNI, "Dr. Yuni Kartika, S.T., M.Kom.", new Akun());

        mkAsd = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        mkJarkom = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        mkPbo = new MataKuliah("IF2210", "Pemrograman Berorientasi Objek", (short) 4);
        mkRpl = new MataKuliah("IF3250", "Rekayasa Perangkat Lunak", (short) 3);

        mkbAsd = new MataKuliahBuka(1, mkAsd, SEMESTER, dosenBudi);
        mkbJarkom = new MataKuliahBuka(2, mkJarkom, SEMESTER, dosenBudi);
        mkbPbo = new MataKuliahBuka(3, mkPbo, SEMESTER, dosenWidodo);
        mkbRpl = new MataKuliahBuka(4, mkRpl, SEMESTER, dosenYuni);

        kelasAsd = new Kelas(101, mkbAsd, "A", dosenBudi);

        // Monday 2026-10-19 08:00 - 10:00 (proctored by Budi)
        ujianAsdUts = new Ujian(
            10, mkbAsd, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012"
        );

        // Tuesday 2026-10-20 08:00 - 10:00
        ujianPboUtsConflict = new Ujian(
            20, mkbPbo, "UTS", LocalDate.of(2026, 10, 20),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Lab Komputer 2"
        );

        // Wednesday 2026-10-21 08:00 - 10:00 (proctored by Widodo for swap testing)
        ujianJarkomUts = new Ujian(
            30, mkbJarkom, "UTS", LocalDate.of(2026, 10, 21),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9013"
        );

        // Thursday 2026-12-10 13:00 - 15:00 (Lab exam with 2 proctors: Widodo & Yuni)
        ujianAsdLabUas = new Ujian(
            40, mkbAsd, "UAS", LocalDate.of(2026, 12, 10),
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Lab Komputer 1"
        );

        // Friday 2026-12-11 08:00 - 10:00 (0 proctors, no conflict)
        ujianRplUasFree = new Ujian(
            50, mkbRpl, "UAS", LocalDate.of(2026, 12, 11),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9122"
        );
    }

    @Test
    void listSemesterExamsIdentifiesMultiProctorsCapacityAndActiveSemesterConflicts() {
        Ujian ujianOverlapMonday = new Ujian(
            60, mkbPbo, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(9, 0), LocalTime.of(11, 0), "Ruang 9014"
        );
        Ujian ujianAfternoonMonday = new Ujian(
            61, mkbRpl, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9015"
        );

        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER));
        when(ujianRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(List.of(
            ujianAsdUts, ujianOverlapMonday, ujianAfternoonMonday, ujianAsdLabUas, ujianRplUasFree
        ));
        when(pengawasUjianRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(List.of(
            new PengawasUjian(ujianAsdUts, dosenBudi),
            new PengawasUjian(ujianAsdLabUas, dosenWidodo),
            new PengawasUjian(ujianAsdLabUas, dosenYuni)
        ));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(List.of(kelasAsd));
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());

        JadwalMengawasResponseDTO response = service.getJadwalMengawas(NIDN_BUDI);

        assertEquals(SEMESTER, response.semesterCode());
        assertEquals(SEMESTER, response.selectedSemester());
        assertTrue(response.isSemesterTerbaru());
        assertEquals("Semester Ganjil 2026/2027", response.semesterLabel());
        assertEquals(1, response.myProctoringList().size());
        assertEquals(10, response.myProctoringList().get(0).idUjian());
        assertEquals(5, response.semesterExams().size());

        // Exam 60 overlaps Budi's 08:00-10:00 proctoring on 2026-10-19
        UjianMengawasItemDTO overlapExam = response.semesterExams().stream()
            .filter(e -> e.idUjian().equals(60))
            .findFirst()
            .orElseThrow();
        assertTrue(overlapExam.hasConflict());
        assertEquals(1, overlapExam.conflictDetails().size());
        assertTrue(overlapExam.conflictDetails().get(0).contains("IF2110"));

        // Exam 61 is on the exact same date (2026-10-19) but non-overlapping afternoon slot (13:00-15:00)
        UjianMengawasItemDTO afternoonExam = response.semesterExams().stream()
            .filter(e -> e.idUjian().equals(61))
            .findFirst()
            .orElseThrow();
        assertFalse(afternoonExam.hasConflict());
        assertEquals(3, afternoonExam.maxPengawas());

        // Exam 40 (Lab UAS) has 2 proctors out of max 3 and no conflict
        UjianMengawasItemDTO labExam = response.semesterExams().stream()
            .filter(e -> e.idUjian().equals(40))
            .findFirst()
            .orElseThrow();
        assertEquals(2, labExam.jumlahPengawas());
        assertEquals(3, labExam.maxPengawas());
        assertFalse(labExam.isAssignedToMe());
        assertFalse(labExam.hasConflict());

        // Exam 50 (RPL UAS) has 0 proctors out of max 3 and no conflict
        UjianMengawasItemDTO unassignedExam = response.semesterExams().stream()
            .filter(e -> e.idUjian().equals(50))
            .findFirst()
            .orElseThrow();
        assertEquals(0, unassignedExam.jumlahPengawas());
        assertEquals(3, unassignedExam.maxPengawas());
        assertFalse(unassignedExam.hasConflict());
    }

    @Test
    void regularLecturesDoNotTriggerExamProctoringConflict() {
        when(ujianRepository.findByIdWithDetails(20)).thenReturn(Optional.of(ujianPboUtsConflict));
        when(dosenRepository.findByNomorIndukDosen(NIDN_BUDI)).thenReturn(Optional.of(dosenBudi));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(20, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(20)).thenReturn(0L);
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN_BUDI, SEMESTER))
            .thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(List.of(kelasAsd));

        loginSebagaiDosen(NIDN_BUDI);
        ResponseEntity<JadwalMengawasActionResponseDTO> res = controller.pilihJadwalMengawas(
            new PilihMengawasRequestDTO(20, false)
        );

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertNotNull(res.getBody());
        assertTrue(res.getBody().success());
        assertFalse(res.getBody().conflict());
        verify(pengawasUjianRepository).save(any(PengawasUjian.class));
    }

    @Test
    void multipleNonOverlappingExamsOnSameDateAreAllowed() {
        Ujian backToBackExam = new Ujian(
            62, mkbPbo, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Ruang 9014"
        );
        Ujian afternoonExam = new Ujian(
            63, mkbRpl, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9015"
        );
        PengawasUjian morningProctoring = new PengawasUjian(ujianAsdUts, dosenBudi);

        when(dosenRepository.findByNomorIndukDosen(NIDN_BUDI)).thenReturn(Optional.of(dosenBudi));
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN_BUDI, SEMESTER))
            .thenReturn(List.of(morningProctoring));
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(Collections.emptyList());

        // 1. Back-to-back 10:00-12:00 right after 08:00-10:00 on the same date
        when(ujianRepository.findByIdWithDetails(62)).thenReturn(Optional.of(backToBackExam));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(62, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(62)).thenReturn(0L);

        JadwalMengawasActionResponseDTO backToBackRes = service.pilihJadwalMengawas(
            NIDN_BUDI, new PilihMengawasRequestDTO(62, false)
        );
        assertTrue(backToBackRes.success());
        assertFalse(backToBackRes.conflict());

        // 2. Spaced afternoon slot 13:00-15:00 on the same date
        when(ujianRepository.findByIdWithDetails(63)).thenReturn(Optional.of(afternoonExam));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(63, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(63)).thenReturn(1L);

        JadwalMengawasActionResponseDTO afternoonRes = service.pilihJadwalMengawas(
            NIDN_BUDI, new PilihMengawasRequestDTO(63, false)
        );
        assertTrue(afternoonRes.success());
        assertFalse(afternoonRes.conflict());
        verify(pengawasUjianRepository, times(2)).save(any(PengawasUjian.class));
    }

    @Test
    void noActiveSemesterYieldsEmptyResponseInsteadOfSampleSemester() {
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.empty());

        JadwalMengawasResponseDTO response = service.getJadwalMengawas(NIDN_BUDI);

        assertEquals("Semester Belum Tersedia", response.semesterLabel());
        assertNull(response.semesterCode());
        assertTrue(response.myProctoringList().isEmpty());
        assertTrue(response.semesterExams().isEmpty());
    }

    @Test
    void blankNidnIsRejectedInsteadOfFallingBackToDefaultLecturer() {
        DosenException blank = assertThrows(DosenException.class, () -> service.getJadwalMengawas("  "));
        DosenException missing = assertThrows(DosenException.class, () -> service.getJadwalMengawas(null));

        assertEquals(HttpStatus.BAD_REQUEST, blank.getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatus());
    }

    @Test
    void assignExamWithNoConflictSucceedsEvenWhenTwoOtherProctorsAlreadyAssigned() {
        when(ujianRepository.findByIdWithDetails(40)).thenReturn(Optional.of(ujianAsdLabUas));
        when(dosenRepository.findByNomorIndukDosen(NIDN_BUDI)).thenReturn(Optional.of(dosenBudi));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(40, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(40)).thenReturn(2L);
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN_BUDI, SEMESTER))
            .thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(Collections.emptyList());

        loginSebagaiDosen(NIDN_BUDI);
        ResponseEntity<JadwalMengawasActionResponseDTO> httpRes = controller.pilihJadwalMengawas(
            new PilihMengawasRequestDTO(40, false)
        );

        assertEquals(HttpStatus.OK, httpRes.getStatusCode());
        assertNotNull(httpRes.getBody());
        assertTrue(httpRes.getBody().success());
        assertFalse(httpRes.getBody().conflict());
        assertEquals("Jadwal Berhasil Disimpan", httpRes.getBody().message());

        ArgumentCaptor<PengawasUjian> captor = ArgumentCaptor.forClass(PengawasUjian.class);
        verify(pengawasUjianRepository).save(captor.capture());
        assertEquals(40, captor.getValue().getId().getIdUjian());
        assertEquals(NIDN_BUDI, captor.getValue().getId().getNomorIndukDosen());
    }

    @Test
    void overlappingExamAndPresentationOnSameDateFlagConflictAndIgnoreOlderSemester() {
        Ujian overlappingActiveExam = new Ujian(
            70, mkbJarkom, "UTS", LocalDate.of(2026, 10, 20),
            LocalTime.of(8, 30), LocalTime.of(10, 30), "Ruang 9016"
        );
        MataKuliahBuka mkbOldSemester = new MataKuliahBuka(99, mkRpl, OLD_SEMESTER, dosenBudi);
        Ujian olderSemesterExam = new Ujian(
            71, mkbOldSemester, "UTS", LocalDate.of(2026, 10, 20),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9099"
        );

        Kelompok kel1 = new Kelompok(11, kelasAsd, (short) 1, (short) 4, "Topik Pohon");
        Presentasi presSelasa = new Presentasi(
            99, kel1, LocalDate.of(2026, 10, 20),
            LocalTime.of(9, 0), LocalTime.of(9, 30), "Lab Komputer 1", false, null
        );

        when(ujianRepository.findByIdWithDetails(20)).thenReturn(Optional.of(ujianPboUtsConflict));
        when(dosenRepository.findByNomorIndukDosen(NIDN_BUDI)).thenReturn(Optional.of(dosenBudi));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(20, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(20)).thenReturn(1L);
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN_BUDI, SEMESTER))
            .thenReturn(List.of(
                new PengawasUjian(overlappingActiveExam, dosenBudi),
                new PengawasUjian(olderSemesterExam, dosenBudi)
            ));
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(List.of(presSelasa));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(List.of(kelasAsd));

        // 1. override = false -> returns HTTP 409 Conflict with both active-semester conflicts (exam + presentation), ignores older semester
        loginSebagaiDosen(NIDN_BUDI);
        ResponseEntity<JadwalMengawasActionResponseDTO> conflictRes = controller.pilihJadwalMengawas(
            new PilihMengawasRequestDTO(20, false)
        );

        assertEquals(HttpStatus.CONFLICT, conflictRes.getStatusCode());
        assertNotNull(conflictRes.getBody());
        assertFalse(conflictRes.getBody().success());
        assertTrue(conflictRes.getBody().conflict());
        assertEquals("Jadwal mengawas bentrok dengan jadwal Anda.", conflictRes.getBody().message());
        assertEquals(2, conflictRes.getBody().conflicts().size());
        assertTrue(conflictRes.getBody().conflicts().stream().anyMatch(c -> c.contains("IF3130")));
        assertTrue(conflictRes.getBody().conflicts().stream().anyMatch(c -> c.contains("Presentasi Tugas Besar")));
        assertFalse(conflictRes.getBody().conflicts().stream().anyMatch(c -> c.contains("9099")));
        verify(pengawasUjianRepository, never()).save(any());

        // 2. override = true -> saves record in pengawas_ujian and returns HTTP 200 OK
        ResponseEntity<JadwalMengawasActionResponseDTO> overrideRes = controller.pilihJadwalMengawas(
            new PilihMengawasRequestDTO(20, true)
        );

        assertEquals(HttpStatus.OK, overrideRes.getStatusCode());
        assertNotNull(overrideRes.getBody());
        assertTrue(overrideRes.getBody().success());
        assertFalse(overrideRes.getBody().conflict());
        assertEquals("Jadwal Berhasil Disimpan", overrideRes.getBody().message());
        verify(pengawasUjianRepository, times(1)).save(any(PengawasUjian.class));
    }

    @Test
    void claimRejectsTargetExamWhenAlreadyAtMaxThreeProctors() {
        when(ujianRepository.findByIdWithDetails(40)).thenReturn(Optional.of(ujianAsdLabUas));
        when(dosenRepository.findByNomorIndukDosen(NIDN_BUDI)).thenReturn(Optional.of(dosenBudi));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(40, NIDN_BUDI))).thenReturn(false);
        when(pengawasUjianRepository.countByUjian_IdUjian(40)).thenReturn(3L);

        DosenException claimEx = assertThrows(
            DosenException.class,
            () -> service.pilihJadwalMengawas(NIDN_BUDI, new PilihMengawasRequestDTO(40, true))
        );
        assertEquals(HttpStatus.CONFLICT, claimEx.getStatus());
        assertTrue(claimEx.getMessage().contains("3"));
        verify(pengawasUjianRepository, never()).save(any());
    }

    @Test
    void cancelAssignedExamRemovesRecordAndRejectsIfUnassigned() {
        PengawasUjianId id = new PengawasUjianId(10, NIDN_BUDI);
        when(pengawasUjianRepository.existsById(id)).thenReturn(true);

        JadwalMengawasActionResponseDTO result = service.batalkanJadwalMengawas(NIDN_BUDI, 10);

        assertTrue(result.success());
        assertEquals("Jadwal mengawas berhasil dibatalkan.", result.message());
        verify(pengawasUjianRepository).deleteById(id);

        when(pengawasUjianRepository.existsById(new PengawasUjianId(50, NIDN_BUDI))).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> service.batalkanJadwalMengawas(NIDN_BUDI, 50));
    }

    @Test
    void getJadwalMengawasSupportsLatestDefaultAndHistoricalSemesterScoping() {
        MataKuliahBuka mkbOld = new MataKuliahBuka(99, mkRpl, OLD_SEMESTER, dosenBudi);
        Ujian ujianOld = new Ujian(
            91, mkbOld, "UAS", LocalDate.of(2026, 6, 15),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9099"
        );

        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of(OLD_SEMESTER, SEMESTER));
        when(ujianRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(List.of(ujianAsdUts));
        when(pengawasUjianRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, SEMESTER)).thenReturn(List.of(kelasAsd));
        when(presentasiRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(Collections.emptyList());

        when(ujianRepository.findBySemesterWithDetails(OLD_SEMESTER)).thenReturn(List.of(ujianOld));
        when(pengawasUjianRepository.findBySemesterWithDetails(OLD_SEMESTER))
            .thenReturn(List.of(new PengawasUjian(ujianOld, dosenBudi)));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN_BUDI, OLD_SEMESTER)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterWithDetails(OLD_SEMESTER)).thenReturn(Collections.emptyList());

        JadwalMengawasResponseDTO latestRes = service.getJadwalMengawas(NIDN_BUDI, null);
        assertEquals(SEMESTER, latestRes.selectedSemester());
        assertTrue(latestRes.isSemesterTerbaru());
        assertEquals(2, latestRes.semesterOptions().size());
        assertEquals(SEMESTER, latestRes.semesterOptions().get(0).kode());
        assertEquals(1, latestRes.semesterExams().size());
        assertEquals(10, latestRes.semesterExams().get(0).idUjian());

        JadwalMengawasResponseDTO oldRes = service.getJadwalMengawas(NIDN_BUDI, OLD_SEMESTER);
        assertEquals(OLD_SEMESTER, oldRes.selectedSemester());
        assertFalse(oldRes.isSemesterTerbaru());
        assertEquals(1, oldRes.semesterExams().size());
        assertEquals(91, oldRes.semesterExams().get(0).idUjian());
        assertEquals(1, oldRes.myProctoringList().size());
    }

    @Test
    void mutationsOnHistoricalSemesterExamsAreRejected() {
        MataKuliahBuka mkbOld = new MataKuliahBuka(99, mkRpl, OLD_SEMESTER, dosenBudi);
        Ujian ujianOld = new Ujian(
            91, mkbOld, "UAS", LocalDate.of(2026, 6, 15),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9099"
        );

        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of(SEMESTER, OLD_SEMESTER));
        when(ujianRepository.findByIdWithDetails(91)).thenReturn(Optional.of(ujianOld));
        when(pengawasUjianRepository.existsById(new PengawasUjianId(91, NIDN_BUDI))).thenReturn(true);

        DosenException claimEx = assertThrows(DosenException.class, () ->
            service.pilihJadwalMengawas(NIDN_BUDI, new PilihMengawasRequestDTO(91, false))
        );
        assertEquals(HttpStatus.BAD_REQUEST, claimEx.getStatus());

        DosenException cancelEx = assertThrows(DosenException.class, () ->
            service.batalkanJadwalMengawas(NIDN_BUDI, 91)
        );
        assertEquals(HttpStatus.BAD_REQUEST, cancelEx.getStatus());

        verify(pengawasUjianRepository, never()).save(any());
        verify(pengawasUjianRepository, never()).deleteById(any());
    }
}
