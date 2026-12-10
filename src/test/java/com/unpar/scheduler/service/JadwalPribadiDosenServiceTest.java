package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.jadwalpribadi.JadwalPresentasiItemDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalPribadiDosenResponseDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalRutinItemDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalUjianItemDTO;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.model.entity.Presentasi;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import com.unpar.scheduler.repository.UjianRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JadwalPribadiDosenServiceTest {

    private static final String NIDN = "1975031501";
    private static final String SEMESTER = "25261";

    @Mock
    private DosenRepository dosenRepository;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private KuliahRepository kuliahRepository;
    @Mock
    private PesertaKelasRepository pesertaKelasRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private PresentasiRepository presentasiRepository;
    @Mock
    private AnggotaKelompokRepository anggotaKelompokRepository;
    @Mock
    private MataKuliahBukaRepository mataKuliahBukaRepository;
    @Mock
    private UjianRepository ujianRepository;

    private JadwalPribadiDosenService service;

    private Dosen dosenBudi;
    private MataKuliah mkJarkom;
    private MataKuliahBuka mkbJarkom;
    private Kelas kelasJarkom;
    private Mahasiswa mhsNurul;
    private Mahasiswa mhsAndi;

    @BeforeEach
    void setUp() {
        service = new JadwalPribadiDosenService(
            dosenRepository,
            kelasRepository,
            kuliahRepository,
            pesertaKelasRepository,
            pengawasUjianRepository,
            presentasiRepository,
            anggotaKelompokRepository,
            mataKuliahBukaRepository,
            ujianRepository
        );

        dosenBudi = new Dosen(NIDN, "Dr. Budi Santoso", new Akun());
        mkJarkom = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        mkbJarkom = new MataKuliahBuka(10, mkJarkom, SEMESTER, dosenBudi);
        kelasJarkom = new Kelas(102, mkbJarkom, "B", dosenBudi);
        mhsAndi = new Mahasiswa("6182101001", "Andi Saputra", new Akun());
        mhsNurul = new Mahasiswa("6182101002", "Nurul Hidayah", new Akun());
    }

    private void stubLecturerWithClass() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, SEMESTER)).thenReturn(List.of(kelasJarkom));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(List.of(
            new Kuliah(1, kelasJarkom, dosenBudi, (short) 5, LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9013", "KULIAH"),
            new Kuliah(2, kelasJarkom, dosenBudi, (short) 1, LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9013", "KULIAH"),
            new Kuliah(3, kelasJarkom, dosenBudi, (short) 3, LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9013", "KULIAH")
        ));
        when(pesertaKelasRepository.findByKelasIdsWithMahasiswa(anyCollection())).thenReturn(List.of(
            new PesertaKelas(2, mhsNurul, kelasJarkom),
            new PesertaKelas(1, mhsAndi, kelasJarkom)
        ));
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, SEMESTER)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdsWithDetails(anyCollection())).thenReturn(Collections.emptyList());
    }

    @Test
    void routineCourseContainsScheduleRoomAndSortedStudents() {
        stubLecturerWithClass();

        JadwalPribadiDosenResponseDTO response = service.getJadwalPribadi(NIDN);

        assertEquals(1, response.jadwalRutin().size());
        JadwalRutinItemDTO rutin = response.jadwalRutin().get(0);
        assertEquals(102, rutin.idKelas());
        assertEquals("IF3130", rutin.kodeMatkul());
        assertEquals("Jaringan Komputer", rutin.namaMatkul());
        assertEquals("Kelas B", rutin.namaKelas());
        assertEquals("Senin, Rabu, Jumat (13:00 - 15:00)", rutin.jadwalRingkas());
        assertEquals("Ruang 9013", rutin.ruangan());
        assertEquals(2, rutin.jumlahMahasiswa());
        assertEquals("6182101001", rutin.daftarMahasiswa().get(0).npm());
        assertEquals("Andi Saputra", rutin.daftarMahasiswa().get(0).nama());
        assertEquals("6182101002", rutin.daftarMahasiswa().get(1).npm());
        assertEquals("Nurul Hidayah", rutin.daftarMahasiswa().get(1).nama());
    }

    @Test
    void routineCourseWithDifferentTimesListsEachTimeRange() {
        stubLecturerWithClass();
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(List.of(
            new Kuliah(1, kelasJarkom, dosenBudi, (short) 1, LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9013", "KULIAH"),
            new Kuliah(2, kelasJarkom, dosenBudi, (short) 3, LocalTime.of(13, 0), LocalTime.of(15, 0), "Lab Jaringan", "PRAKTIKUM")
        ));

        JadwalRutinItemDTO rutin = service.getJadwalPribadi(NIDN).jadwalRutin().get(0);

        assertEquals("Senin (08:00 - 10:00); Rabu (13:00 - 15:00)", rutin.jadwalRingkas());
        assertEquals("Ruang 9013, Lab Jaringan", rutin.ruangan());
    }

    @Test
    void examSupervisionSchedulesAreMappedAndSortedByDate() {
        stubLecturerWithClass();
        MataKuliah mkAlpro = new MataKuliah("IF1110", "Algoritma Pemrograman", (short) 4);
        MataKuliahBuka mkbAlpro = new MataKuliahBuka(11, mkAlpro, SEMESTER, dosenBudi);
        Ujian uas = new Ujian(2, mkbJarkom, "UAS", LocalDate.of(2026, 12, 9),
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Ruang 9014");
        Ujian uts = new Ujian(1, mkbAlpro, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012");
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, SEMESTER)).thenReturn(List.of(
            new PengawasUjian(uas, dosenBudi),
            new PengawasUjian(uts, dosenBudi)
        ));

        List<JadwalUjianItemDTO> ujian = service.getJadwalPribadi(NIDN).jadwalUjian();

        assertEquals(2, ujian.size());
        JadwalUjianItemDTO first = ujian.get(0);
        assertEquals(1, first.idUjian());
        assertEquals("UTS", first.jenisUjian());
        assertEquals("2026-10-19", first.tanggal());
        assertEquals("08:00", first.waktuMulai());
        assertEquals("10:00", first.waktuSelesai());
        assertEquals("IF1110", first.kodeMatkul());
        assertEquals("Algoritma Pemrograman", first.namaMatkul());
        assertEquals("Ruang 9012", first.ruangan());
        assertEquals("UAS", ujian.get(1).jenisUjian());
        assertEquals("2026-12-09", ujian.get(1).tanggal());
    }

    @Test
    void scheduledPresentationsIncludeGroupAndSortedMembers() {
        stubLecturerWithClass();
        Kelompok kelompok = new Kelompok(5, kelasJarkom, (short) 2, (short) 4, "Perancangan Topologi Jaringan Kampus");
        Presentasi presentasi = new Presentasi(
            7, kelompok, LocalDate.of(2026, 10, 6),
            LocalTime.of(9, 0), LocalTime.of(9, 30), "Ruang 9122", false, null
        );
        when(presentasiRepository.findByKelasIdsWithDetails(anyCollection())).thenReturn(List.of(presentasi));
        when(anggotaKelompokRepository.findByKelompokIdsWithMahasiswa(anyCollection())).thenReturn(List.of(
            new AnggotaKelompok(2, mhsNurul, kelompok, kelasJarkom),
            new AnggotaKelompok(1, mhsAndi, kelompok, kelasJarkom)
        ));

        List<JadwalPresentasiItemDTO> list = service.getJadwalPribadi(NIDN).jadwalPresentasi();

        assertEquals(1, list.size());
        JadwalPresentasiItemDTO item = list.get(0);
        assertEquals(7, item.idPresentasi());
        assertEquals("2026-10-06", item.tanggal());
        assertEquals("09:00", item.waktuMulai());
        assertEquals("09:30", item.waktuSelesai());
        assertEquals("IF3130", item.kodeMatkul());
        assertEquals("Jaringan Komputer", item.namaMatkul());
        assertEquals("Kelompok 2", item.namaKelompok());
        assertEquals("Perancangan Topologi Jaringan Kampus", item.topik());
        assertEquals("Ruang 9122", item.ruangan());
        assertEquals(2, item.anggotaKelompok().size());
        assertEquals("6182101001", item.anggotaKelompok().get(0).npm());
        assertEquals("Andi Saputra", item.anggotaKelompok().get(0).nama());
        assertEquals("Nurul Hidayah", item.anggotaKelompok().get(1).nama());
    }

    @Test
    void unknownLecturerIsNotFoundInsteadOfSampleData() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.empty());

        DosenException ex = assertThrows(DosenException.class, () -> service.getJadwalPribadi(NIDN));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void blankNidnIsRejectedWithoutTouchingTheDatabase() {
        DosenException blank = assertThrows(DosenException.class, () -> service.getJadwalPribadi(" "));
        DosenException missing = assertThrows(DosenException.class, () -> service.getJadwalPribadi(null));

        assertEquals(HttpStatus.BAD_REQUEST, blank.getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatus());
        verifyNoInteractions(dosenRepository, kelasRepository, kuliahRepository, pesertaKelasRepository,
            pengawasUjianRepository, presentasiRepository, anggotaKelompokRepository);
    }

    @Test
    void noSemesterYieldsEmptySchedulesInsteadOfSampleData() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.empty());

        JadwalPribadiDosenResponseDTO response = service.getJadwalPribadi(NIDN);

        assertEquals("Semester Belum Tersedia", response.semesterAktif());
        assertTrue(response.jadwalRutin().isEmpty());
        assertTrue(response.jadwalUjian().isEmpty());
        assertTrue(response.jadwalPresentasi().isEmpty());
    }

    @Test
    void lecturerWithoutClassesHasNoRoutineButStillSeesExamSupervision() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, SEMESTER)).thenReturn(Collections.emptyList());
        Ujian uts = new Ujian(1, mkbJarkom, "UTS", LocalDate.of(2025, 10, 20),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012");
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, SEMESTER))
            .thenReturn(List.of(new PengawasUjian(uts, dosenBudi)));

        JadwalPribadiDosenResponseDTO response = service.getJadwalPribadi(NIDN);

        assertTrue(response.jadwalRutin().isEmpty());
        assertTrue(response.jadwalPresentasi().isEmpty());
        assertEquals(1, response.jadwalUjian().size());
        assertEquals("UTS", response.jadwalUjian().get(0).jenisUjian());
        verifyNoInteractions(pesertaKelasRepository, presentasiRepository);
    }

    @Test
    void responsibleLecturerWhoDoesNotTeachSeesTheClassSchedule() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, SEMESTER)).thenReturn(List.of(kelasJarkom));
        Dosen pengajar = new Dosen("1980010101", "Dr. Hendra", new Akun());
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(List.of(
            new Kuliah(9, kelasJarkom, pengajar, (short) 2, LocalTime.of(9, 0), LocalTime.of(11, 0), "Ruang 9121", "KULIAH")
        ));
        when(pesertaKelasRepository.findByKelasIdsWithMahasiswa(anyCollection())).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, SEMESTER)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdsWithDetails(anyCollection())).thenReturn(Collections.emptyList());

        JadwalRutinItemDTO rutin = service.getJadwalPribadi(NIDN).jadwalRutin().get(0);

        assertEquals("Selasa (09:00 - 11:00)", rutin.jadwalRingkas());
        assertEquals("Ruang 9121", rutin.ruangan());
    }

    @Test
    void classWithoutScheduleShowsPlaceholderTextInsteadOfInventedTimes() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, SEMESTER)).thenReturn(List.of(kelasJarkom));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(pesertaKelasRepository.findByKelasIdsWithMahasiswa(anyCollection())).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, SEMESTER)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdsWithDetails(anyCollection())).thenReturn(Collections.emptyList());

        JadwalRutinItemDTO rutin = service.getJadwalPribadi(NIDN).jadwalRutin().get(0);

        assertEquals("Jadwal belum ditetapkan", rutin.jadwalRingkas());
        assertEquals("-", rutin.ruangan());
        assertEquals(0, rutin.jumlahMahasiswa());
    }

    @Test
    void activeSemesterIsResolvedFromLatestSemesterOverallAndFormattedAsLabel() {
        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("26271"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "26271")).thenReturn(List.of(kelasJarkom));
        when(kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(102, NIDN)).thenReturn(Collections.emptyList());
        when(pesertaKelasRepository.findByKelasIdsWithMahasiswa(anyCollection())).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findByDosenAndSemesterWithDetails(NIDN, "26271")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdsWithDetails(anyCollection())).thenReturn(Collections.emptyList());

        JadwalPribadiDosenResponseDTO response = service.getJadwalPribadi(NIDN);

        assertEquals("Semester Ganjil 2026/2027", response.semesterAktif());
        assertEquals(1, response.jadwalRutin().size());
    }

    @Test
    void twoWeekExamCalendarSkipsKuliahAndLoadsProctoringAndPresentations() {
        LocalDate utsWeek2Mon = LocalDate.of(2026, 10, 26);
        LocalDate utsWeek2Fri = LocalDate.of(2026, 10, 30);
        Ujian uts = new Ujian(1, mkbJarkom, "UTS", LocalDate.of(2026, 10, 28),
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Ruang 9013");
        Kelompok kel = new Kelompok(5, kelasJarkom, (short) 1, (short) 4, "Topik Jarkom");
        Presentasi pres = new Presentasi(
            9, kel, LocalDate.of(2026, 10, 29), LocalTime.of(13, 0), LocalTime.of(13, 30), "Lab Komputer 1", false, null
        );

        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("26271", "25261"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "25261")).thenReturn(List.of(kelasJarkom));
        when(ujianRepository.findRentangTanggalUjianBySemester("25261")).thenReturn(List.<Object[]>of(
            new Object[]{"UTS", LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 28)}
        ));
        when(pengawasUjianRepository.findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(
            eq("25261"), eq(utsWeek2Mon), eq(utsWeek2Fri), anyCollection()))
            .thenReturn(List.of(new PengawasUjian(uts, dosenBudi)));
        when(presentasiRepository.findBySemesterAndTanggalBetweenAndKelasIdsWithDetails(
            eq("25261"), eq(utsWeek2Mon), eq(utsWeek2Fri), anyCollection()))
            .thenReturn(List.of(pres));

        JadwalPribadiDosenResponseDTO res = service.getJadwalPribadi(NIDN, "25261", utsWeek2Mon);

        assertEquals("25261", res.semesterKode());
        assertFalse(res.isSemesterTerbaru());
        assertEquals(List.of("26271", "25261"), res.daftarSemester().stream().map(s -> s.kode()).toList());
        assertNotNull(res.kalenderPekanan());
        assertEquals("UTS", res.kalenderPekanan().jenisPekan());
        assertEquals("Pekan UTS \u00B7 Minggu 2", res.kalenderPekanan().labelPekan());
        assertEquals("2026-10-19", res.kalenderPekanan().utsStartDate());
        assertEquals(2, res.kalenderPekanan().agendaList().size());
        assertEquals("UJIAN", res.kalenderPekanan().agendaList().get(0).kategori());
        assertEquals("PRESENTASI", res.kalenderPekanan().agendaList().get(1).kategori());

        verify(kuliahRepository, never()).findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261"));
    }

    @Test
    void normalWeekCalendarLoadsLecturesScopedToSelectedSemester() {
        LocalDate normalMon = LocalDate.of(2026, 10, 5);
        LocalDate normalFri = LocalDate.of(2026, 10, 9);
        Kuliah kul = new Kuliah(1, kelasJarkom, dosenBudi, (short) 2,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9013", "KULIAH");

        when(dosenRepository.findByNomorIndukDosen(NIDN)).thenReturn(Optional.of(dosenBudi));
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("26271", "25261"));
        when(kelasRepository.findKelasDosenPadaSemester(NIDN, "26271")).thenReturn(List.of(kelasJarkom));
        when(ujianRepository.findRentangTanggalUjianBySemester("26271")).thenReturn(List.<Object[]>of(
            new Object[]{"UTS", LocalDate.of(2026, 10, 19), LocalDate.of(2026, 10, 23)}
        ));
        when(kuliahRepository.findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("26271")))
            .thenReturn(List.of(kul));
        when(presentasiRepository.findBySemesterAndTanggalBetweenAndKelasIdsWithDetails(
            eq("26271"), eq(normalMon), eq(normalFri), anyCollection()))
            .thenReturn(Collections.emptyList());

        JadwalPribadiDosenResponseDTO res = service.getJadwalPribadi(NIDN, null, normalMon);

        assertEquals("26271", res.semesterKode());
        assertTrue(res.isSemesterTerbaru());
        assertEquals("PERKULIAHAN", res.kalenderPekanan().jenisPekan());
        assertEquals("Pekan Perkuliahan", res.kalenderPekanan().labelPekan());
        assertEquals(1, res.kalenderPekanan().agendaList().size());
        assertEquals("KULIAH", res.kalenderPekanan().agendaList().get(0).kategori());
        assertEquals("2026-10-06", res.kalenderPekanan().agendaList().get(0).tanggal());
        verify(pengawasUjianRepository, never())
            .findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(any(), any(), any(), anyCollection());
    }
}
