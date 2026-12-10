package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.dashboard.DosenDashboardSummaryDTO;
import com.unpar.scheduler.dto.dashboard.MataKuliahAjarItemDTO;
import com.unpar.scheduler.dto.penjadwalan.BarisMatriksMingguanDTO;
import com.unpar.scheduler.dto.penjadwalan.CekBentrokRequestDTO;
import com.unpar.scheduler.dto.penjadwalan.CekBentrokResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.KelasPenjadwalanDTO;
import com.unpar.scheduler.dto.penjadwalan.KelompokPenjadwalanDTO;
import com.unpar.scheduler.dto.penjadwalan.MatriksMingguanResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.MatriksPenjadwalanResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.PresentasiTerjadwalDTO;
import com.unpar.scheduler.dto.penjadwalan.RuanganOptionDTO;
import com.unpar.scheduler.dto.penjadwalan.SelMatriksMingguanDTO;
import com.unpar.scheduler.dto.penjadwalan.SemesterPenjadwalanContextDTO;
import com.unpar.scheduler.dto.penjadwalan.SimpanPresentasiRequestDTO;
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
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KelompokRepository;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PenjadwalanServiceTest {

    @Mock
    private DosenDashboardService dosenDashboardService;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private KelompokRepository kelompokRepository;
    @Mock
    private AnggotaKelompokRepository anggotaKelompokRepository;
    @Mock
    private PesertaKelasRepository pesertaKelasRepository;
    @Mock
    private KuliahRepository kuliahRepository;
    @Mock
    private UjianRepository ujianRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private PresentasiRepository presentasiRepository;
    @Mock
    private MataKuliahBukaRepository mataKuliahBukaRepository;

    private PenjadwalanService penjadwalanService;

    private Dosen dosenBudi;
    private MataKuliah mkJarkom;
    private MataKuliah mkAsd;
    private MataKuliahBuka mkbJarkom;
    private MataKuliahBuka mkbAsd;
    private Kelas kelasJarkom;
    private Kelas kelasAsd;
    private Kelompok kelompok1;
    private Mahasiswa mhsAndi;
    private Mahasiswa mhsNurul;

    @BeforeEach
    void setUp() {
        penjadwalanService = new PenjadwalanService(
            dosenDashboardService,
            kelasRepository,
            kelompokRepository,
            anggotaKelompokRepository,
            pesertaKelasRepository,
            kuliahRepository,
            ujianRepository,
            pengawasUjianRepository,
            presentasiRepository,
            mataKuliahBukaRepository
        );

        Akun akunDosen = new Akun();
        dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", akunDosen);

        mkJarkom = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        mkAsd = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);

        mkbJarkom = new MataKuliahBuka(10, mkJarkom, "25261", dosenBudi);
        mkbAsd = new MataKuliahBuka(11, mkAsd, "25261", dosenBudi);

        kelasJarkom = new Kelas(102, mkbJarkom, "B", dosenBudi);
        kelasAsd = new Kelas(105, mkbAsd, "A", dosenBudi);

        kelompok1 = new Kelompok(1, kelasJarkom, (short) 1, (short) 4, "Perancangan Topologi Jaringan Kampus");
        mhsAndi = new Mahasiswa("6182101001", "Andi Saputra", new Akun());
        mhsNurul = new Mahasiswa("6182101002", "Nurul Hidayah", new Akun());
    }

    @Test
    void testOverlapPredicate() {
        assertTrue(PenjadwalanService.isOverlapping(
            LocalTime.of(8, 0), LocalTime.of(9, 0),
            LocalTime.of(8, 30), LocalTime.of(9, 30)
        ));
        assertFalse(PenjadwalanService.isOverlapping(
            LocalTime.of(8, 0), LocalTime.of(9, 0),
            LocalTime.of(9, 0), LocalTime.of(10, 0)
        ));
    }

    @Test
    void testKelompokLeaderFlagAndMetadata() {
        AnggotaKelompok ak1 = new AnggotaKelompok(1, mhsAndi, kelompok1, kelasJarkom);
        AnggotaKelompok ak2 = new AnggotaKelompok(2, mhsNurul, kelompok1, kelasJarkom);

        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1));
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(List.of(ak1, ak2));
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(Collections.emptyList());

        List<KelompokPenjadwalanDTO> groups = penjadwalanService.getKelompokByKelas(102);
        assertEquals(1, groups.size());
        KelompokPenjadwalanDTO g = groups.get(0);
        assertEquals(1, g.noKelompok());
        assertEquals(2, g.anggota().size());
        assertTrue(g.anggota().get(0).isKetua());
        assertFalse(g.anggota().get(1).isKetua());
    }

    @Test
    void testWeeklyMatrixStatesAndRowSpan() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        LocalDate friday = LocalDate.of(2026, 10, 9);

        AnggotaKelompok akAndi = new AnggotaKelompok(1, mhsAndi, kelompok1, kelasJarkom);
        PesertaKelas pkAndiAsd = new PesertaKelas(1, mhsAndi, kelasAsd);

        // Monday 08:00 - 10:00: Student Andi has Kuliah ASD (BENTROK_MAHASISWA)
        Dosen dosenLain = new Dosen("1980010101", "Dr. Hendra", new Akun());
        Kuliah kuliahAsdMhs = new Kuliah(
            50, kelasAsd, dosenLain, (short) 1,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9121", "KULIAH"
        );

        // Tuesday 10:00 - 12:00: Lecturer Budi teaches another class (BENTROK_DOSEN)
        Kuliah kuliahDosenLain = new Kuliah(
            51, kelasAsd, dosenBudi, (short) 2,
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Lab Komputer 1", "KULIAH"
        );

        // Wednesday 13:00 - 15:00: Jarkom Regular Class (PRIORITAS_KELAS)
        Kuliah kuliahRegulerJarkom = new Kuliah(
            52, kelasJarkom, dosenBudi, (short) 3,
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9122", "KULIAH"
        );

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1));
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(List.of(kuliahRegulerJarkom));
        when(kuliahRepository.findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261")))
            .thenReturn(List.of(kuliahDosenLain, kuliahRegulerJarkom));
        when(presentasiRepository.findBySemesterAndTanggalBetweenWithDetails("25261", monday, friday))
            .thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(List.of(akAndi));
        when(pesertaKelasRepository.findByNpmInAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(List.of(pkAndiAsd));
        when(kuliahRepository.findByKelasIdsAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(List.of(kuliahAsdMhs));
        when(anggotaKelompokRepository.findByMahasiswaNpmInWithDetails(anyCollection())).thenReturn(List.of(akAndi));
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(Collections.emptyList());

        MatriksMingguanResponseDTO matrix = penjadwalanService.getMatriksMingguan(102, 1, monday, "1975031501");

        assertNotNull(matrix);
        assertEquals("PERKULIAHAN", matrix.jenisPekan());
        assertEquals("Pekan Perkuliahan", matrix.labelPekan());
        assertEquals("25261", matrix.semesterAkademik());
        assertEquals(5, matrix.hariList().size());
        assertEquals(11, matrix.barisList().size());
        assertEquals("05 Oktober 2026 - 09 Oktober 2026", matrix.rentangTanggalLabel());

        // Row 08:00 - 09:00 (index 1), Monday (index 0) -> BENTROK_MAHASISWA with rowSpan=2
        BarisMatriksMingguanDTO row08 = matrix.barisList().get(1);
        SelMatriksMingguanDTO mon08 = row08.selList().get(0);
        assertEquals("BENTROK_MAHASISWA", mon08.status());
        assertEquals(2, mon08.rowSpan());
        assertFalse(mon08.skipRender());
        assertEquals("08:00 - 10:00", mon08.labelRentangJam());
        assertEquals("Andi (Kuliah Algoritma dan Struktur Data)", mon08.deskripsi());

        // Row 09:00 - 10:00 (index 2), Monday (index 0) -> skipRender=true
        SelMatriksMingguanDTO mon09 = matrix.barisList().get(2).selList().get(0);
        assertTrue(mon09.skipRender());

        // Row 10:00 - 11:00 (index 3), Tuesday (index 1) -> BENTROK_DOSEN with rowSpan=2
        SelMatriksMingguanDTO tue10 = matrix.barisList().get(3).selList().get(1);
        assertEquals("BENTROK_DOSEN", tue10.status());
        assertEquals(2, tue10.rowSpan());
        assertEquals("Mengajar Algoritma dan Struktur Data (Kelas A)", tue10.deskripsi());

        // Row 13:00 - 14:00 (index 6), Wednesday (index 2) -> PRIORITAS_KELAS with rowSpan=2
        SelMatriksMingguanDTO wed13 = matrix.barisList().get(6).selList().get(2);
        assertEquals("PRIORITAS_KELAS", wed13.status());
        assertEquals(2, wed13.rowSpan());
        assertEquals("Jam Reguler Jaringan Komputer", wed13.badgeText());
        assertEquals("Aman, Semua Bisa Hadir", wed13.deskripsi());
    }

    @Test
    void testSimpanPresentasi_ForceOverrideBehavior() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        AnggotaKelompok akAndi = new AnggotaKelompok(1, mhsAndi, kelompok1, kelasJarkom);
        PesertaKelas pkAndiAsd = new PesertaKelas(1, mhsAndi, kelasAsd);
        Dosen dosenLain = new Dosen("1980010101", "Dr. Hendra", new Akun());
        Kuliah kuliahAsdMhs = new Kuliah(
            50, kelasAsd, dosenLain, (short) 1,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9121", "KULIAH"
        );

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1));
        when(kelompokRepository.findById(1)).thenReturn(Optional.of(kelompok1));
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(eq((short) 1), anyCollection(), eq("25261")))
            .thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(eq("25261"), eq(monday), anyCollection()))
            .thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalWithDetails("25261", monday)).thenReturn(Collections.emptyList());

        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(List.of(akAndi));
        when(pesertaKelasRepository.findByNpmInAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(List.of(pkAndiAsd));
        when(kuliahRepository.findByHariAndKelasIdsAndSemesterWithDetails(eq((short) 1), anyCollection(), eq("25261")))
            .thenReturn(List.of(kuliahAsdMhs));
        when(ujianRepository.findBySemesterAndTanggalAndMatkulBukaIds(eq("25261"), eq(monday), anyCollection()))
            .thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByMahasiswaNpmInWithDetails(anyCollection())).thenReturn(List.of(akAndi));
        when(presentasiRepository.findBySemesterAndTanggalAndKelompokIdsWithDetails(eq("25261"), eq(monday), anyCollection()))
            .thenReturn(Collections.emptyList());

        when(kuliahRepository.findByHariAndRuanganAndSemesterWithDetails((short) 1, "Ruang 9122", "25261")).thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelompok_IdKelompok(1)).thenReturn(List.of(akAndi));

        // 1. Without forceOverride -> throws ConflictScheduleException (HTTP 409)
        assertThrows(ConflictScheduleException.class, () ->
            penjadwalanService.simpanPresentasi(new SimpanPresentasiRequestDTO(
                102, 1, "Ruang 9122", "Ruang 9122", monday.toString(), "08:00", "08:30", 30, null, false, "1975031501"
            ))
        );

        // 2. With forceOverride = true -> succeeds over partial student conflict
        when(presentasiRepository.save(any(Presentasi.class))).thenAnswer(inv -> {
            Presentasi p = inv.getArgument(0);
            p.setIdPresentasi(88);
            assertTrue(p.getAdaBentrok());
            return p;
        });

        PresentasiTerjadwalDTO saved = penjadwalanService.simpanPresentasi(new SimpanPresentasiRequestDTO(
            102, 1, "Ruang 9122", "Ruang 9122", monday.toString(), "08:00", "08:30", 30, null, true, "1975031501"
        ));

        assertNotNull(saved);
        assertEquals(88, saved.idPresentasi());
        assertEquals("08:00", saved.jamMulai());
        assertEquals("08:30", saved.jamSelesai());
    }

    @Test
    void testSimpanPresentasiWhenSlotAvailable() {
        LocalDate monday = LocalDate.of(2026, 10, 5);

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1));
        when(kelompokRepository.findById(1)).thenReturn(Optional.of(kelompok1));
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(eq((short) 1), anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(eq("25261"), eq(monday), anyCollection())).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalWithDetails("25261", monday)).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndRuanganAndSemesterWithDetails((short) 1, "Ruang 9122", "25261")).thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelompok_IdKelompok(1)).thenReturn(Collections.emptyList());

        when(presentasiRepository.save(any(Presentasi.class))).thenAnswer(inv -> {
            Presentasi p = inv.getArgument(0);
            p.setIdPresentasi(77);
            return p;
        });

        CekBentrokResponseDTO check = penjadwalanService.cekBentrok(new CekBentrokRequestDTO(
            102, 1, "Ruang 9122", monday.toString(), "10:00", 30, "1975031501"
        ));
        assertFalse(check.adaBentrok());

        PresentasiTerjadwalDTO saved = penjadwalanService.simpanPresentasi(new SimpanPresentasiRequestDTO(
            102, 1, "Ruang 9122", "Ruang 9122", monday.toString(), "10:00", "10:30", 30, "Presentasi Akhir", false, "1975031501"
        ));

        assertNotNull(saved);
        assertEquals(77, saved.idPresentasi());
        assertEquals("10:00", saved.jamMulai());
        assertEquals("10:30", saved.jamSelesai());

        MatriksPenjadwalanResponseDTO matriks = penjadwalanService.getMatriksHarian(102, "Ruang 9122", monday, null, "1975031501");
        assertEquals(10, matriks.slots().size());
    }

    @Test
    void testWeeklyMatrix_BlocksAlreadyScheduledPresentationSlots() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        LocalDate wednesday = LocalDate.of(2026, 10, 7);
        LocalDate friday = LocalDate.of(2026, 10, 9);

        Kelompok kelompok2 = new Kelompok(2, kelasJarkom, (short) 2, (short) 4, "Sistem Keamanan Jaringan");

        Presentasi presKel1 = new Presentasi(
            99, kelompok1, wednesday, LocalTime.of(9, 0), LocalTime.of(9, 30), "Lab Komputer 1", false, null
        );

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1, kelompok2));
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalBetweenWithDetails("25261", monday, friday))
            .thenReturn(List.of(presKel1));
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(List.of(presKel1));

        // 1. Matrix for Kelompok 1 (the scheduled group) -> slot 09:00 - 10:00 on Wednesday MUST be TERJADWAL
        MatriksMingguanResponseDTO matrixKel1 = penjadwalanService.getMatriksMingguan(102, 1, monday, "1975031501");
        assertNotNull(matrixKel1);
        BarisMatriksMingguanDTO row09 = matrixKel1.barisList().get(2); // 09:00 - 10:00 is index 2
        assertEquals("09:00 - 10:00", row09.labelWaktu());
        SelMatriksMingguanDTO wed09Kel1 = row09.selList().get(2); // Wednesday is index 2
        assertEquals("TERJADWAL", wed09Kel1.status());
        assertEquals("Terjadwal", wed09Kel1.badgeText());
        assertEquals("Kelompok 1\nJaringan Komputer\n09.00 - 09.30", wed09Kel1.deskripsi());
        assertEquals(Integer.valueOf(99), wed09Kel1.idPresentasiTerjadwal());
        assertTrue(wed09Kel1.intervalTerpakai().contains("09:00-09:30"));

        // 2. Matrix for 30-min Kelompok 2 when only 09:00-09:30 is booked -> TERSEDIA_SEBAGIAN
        MatriksMingguanResponseDTO matrixKel2 = penjadwalanService.getMatriksMingguan(102, 2, monday, "1975031501", 30);
        assertNotNull(matrixKel2);
        SelMatriksMingguanDTO wed09Kel2 = matrixKel2.barisList().get(2).selList().get(2);
        assertEquals("TERSEDIA_SEBAGIAN", wed09Kel2.status());
        assertEquals("Kosong (09.30 - 10.00)", wed09Kel2.badgeText());
        assertEquals("Terisi: Kelompok 1 \u00b7 09.00 - 09.30", wed09Kel2.deskripsi());
        assertTrue(wed09Kel2.intervalTerpakai().contains("09:00-09:30"));

        // 3. Matrix for 60-min group when 09:00-09:30 is booked -> no 60-min subslot fits -> BENTROK_DOSEN
        MatriksMingguanResponseDTO matrix60Min = penjadwalanService.getMatriksMingguan(102, 2, monday, "1975031501", 60);
        SelMatriksMingguanDTO wed09Kel2Full = matrix60Min.barisList().get(2).selList().get(2);
        assertEquals("BENTROK_DOSEN", wed09Kel2Full.status());
        assertEquals("Dosen Sibuk", wed09Kel2Full.badgeText());
        assertEquals("Menguji Kelompok 1\nJaringan Komputer\n09.00 - 09.30", wed09Kel2Full.deskripsi());

        // 4. Cross-course check: 30-min Kelompok 1 in ASD (idKelas=105) sees partial free subslot 09:30-10:00
        Kelompok kelompok1Asd = new Kelompok(3, kelasAsd, (short) 1, (short) 4, "Struktur Data");
        when(kelasRepository.findByIdWithDetails(105)).thenReturn(Optional.of(kelasAsd));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(105)).thenReturn(List.of(kelompok1Asd));
        when(kuliahRepository.findByKelas_IdKelas(105)).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(105)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(105)).thenReturn(Collections.emptyList());

        MatriksMingguanResponseDTO matrixAsd30 = penjadwalanService.getMatriksMingguan(105, 3, monday, "1975031501", 30);
        SelMatriksMingguanDTO wed09Asd30 = matrixAsd30.barisList().get(2).selList().get(2);
        assertEquals("TERSEDIA_SEBAGIAN", wed09Asd30.status());
        assertTrue(wed09Asd30.intervalTerpakai().contains("09:00-09:30"));

        // 5. Cross-course 60-min check & full-hour booked check -> BENTROK_DOSEN
        MatriksMingguanResponseDTO matrixAsd60 = penjadwalanService.getMatriksMingguan(105, 3, monday, "1975031501", 60);
        SelMatriksMingguanDTO wed09Asd60 = matrixAsd60.barisList().get(2).selList().get(2);
        assertEquals("BENTROK_DOSEN", wed09Asd60.status());
        assertEquals("Dosen Sibuk", wed09Asd60.badgeText());
        assertEquals("Menguji Kelompok 1\nJaringan Komputer\n09.00 - 09.30", wed09Asd60.deskripsi());
    }

    @Test
    void testPartialHourSubSlot_SaveAdjacentHalfHourAndBlockFullHour() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        LocalDate wednesday = LocalDate.of(2026, 10, 7);
        LocalDate friday = LocalDate.of(2026, 10, 9);

        Kelompok kelompok2 = new Kelompok(2, kelasJarkom, (short) 2, (short) 4, "Sistem Keamanan Jaringan");
        Kelompok kelompok3 = new Kelompok(3, kelasJarkom, (short) 3, (short) 4, "Optimasi Routing");

        Presentasi presKel1 = new Presentasi(
            99, kelompok1, wednesday, LocalTime.of(9, 0), LocalTime.of(9, 30), "Lab Komputer 1", false, null
        );
        Presentasi presKel2 = new Presentasi(
            100, kelompok2, wednesday, LocalTime.of(9, 30), LocalTime.of(10, 0), "Lab Komputer 1", false, null
        );

        // Step A: Save Kelompok 2 at 09:30 - 10:00 right after Kelompok 1 (09:00 - 09:30)
        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok1, kelompok2, kelompok3));
        when(kelompokRepository.findById(2)).thenReturn(Optional.of(kelompok2));
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(eq((short) 3), anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(eq("25261"), eq(wednesday), anyCollection())).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalWithDetails("25261", wednesday)).thenReturn(List.of(presKel1));
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndRuanganAndSemesterWithDetails((short) 3, "Lab Komputer 1", "25261")).thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", wednesday, "Lab Komputer 1")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", wednesday, "Lab Komputer 1")).thenReturn(List.of(presKel1));
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(List.of(presKel1));
        when(anggotaKelompokRepository.findByKelompok_IdKelompok(2)).thenReturn(Collections.emptyList());
        when(presentasiRepository.save(any(Presentasi.class))).thenAnswer(inv -> {
            Presentasi p = inv.getArgument(0);
            p.setIdPresentasi(100);
            return p;
        });

        PresentasiTerjadwalDTO savedKel2 = penjadwalanService.simpanPresentasi(new SimpanPresentasiRequestDTO(
            102, 2, "Lab Komputer 1", "Lab Komputer 1", wednesday.toString(), "09:30", "10:00", 30, null, false, "1975031501"
        ));
        assertNotNull(savedKel2);
        assertEquals("09:30", savedKel2.jamMulai());
        assertEquals("10:00", savedKel2.jamSelesai());

        // Step B: Once both 09:00-09:30 and 09:30-10:00 are booked (even if returned unsorted),
        // Kelompok 3 and another course (ASD) see aggregated BENTROK_DOSEN
        when(kuliahRepository.findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalBetweenWithDetails("25261", monday, friday))
            .thenReturn(List.of(presKel2, presKel1));

        MatriksMingguanResponseDTO matrixKel3 = penjadwalanService.getMatriksMingguan(102, 3, monday, "1975031501", 30);
        SelMatriksMingguanDTO wed09Kel3 = matrixKel3.barisList().get(2).selList().get(2);
        assertEquals("BENTROK_DOSEN", wed09Kel3.status());
        assertEquals("Dosen Sibuk", wed09Kel3.badgeText());
        assertEquals("Menguji Kelompok 1 & Kelompok 2\nJaringan Komputer\n09.00 - 10.00", wed09Kel3.deskripsi());
        assertTrue(wed09Kel3.intervalTerpakai().contains("09:00-09:30"));
        assertTrue(wed09Kel3.intervalTerpakai().contains("09:30-10:00"));

        Kelompok kelompok1Asd = new Kelompok(10, kelasAsd, (short) 1, (short) 4, "Struktur Data");
        when(kelasRepository.findByIdWithDetails(105)).thenReturn(Optional.of(kelasAsd));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(105)).thenReturn(List.of(kelompok1Asd));
        when(kuliahRepository.findByKelas_IdKelas(105)).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(105)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(105)).thenReturn(Collections.emptyList());

        MatriksMingguanResponseDTO matrixAsd = penjadwalanService.getMatriksMingguan(105, 10, monday, "1975031501", 30);
        SelMatriksMingguanDTO wed09Asd = matrixAsd.barisList().get(2).selList().get(2);
        assertEquals("BENTROK_DOSEN", wed09Asd.status());
        assertEquals("Dosen Sibuk", wed09Asd.badgeText());
        assertEquals("Menguji Kelompok 1 & Kelompok 2\nJaringan Komputer\n09.00 - 10.00", wed09Asd.deskripsi());

        // Step C: Multi-presentation partial hour (e.g., two 15-min slots leaving 09:30-10:00 free)
        Presentasi pres15a = new Presentasi(
            101, kelompok1, wednesday, LocalTime.of(9, 0), LocalTime.of(9, 15), "Lab Komputer 1", false, null
        );
        Presentasi pres15b = new Presentasi(
            102, kelompok2, wednesday, LocalTime.of(9, 15), LocalTime.of(9, 30), "Lab Komputer 1", false, null
        );
        when(presentasiRepository.findBySemesterAndTanggalBetweenWithDetails("25261", monday, friday))
            .thenReturn(List.of(pres15b, pres15a));

        MatriksMingguanResponseDTO matrixPartialMulti = penjadwalanService.getMatriksMingguan(102, 3, monday, "1975031501", 30);
        SelMatriksMingguanDTO wed09PartialMulti = matrixPartialMulti.barisList().get(2).selList().get(2);
        assertEquals("TERSEDIA_SEBAGIAN", wed09PartialMulti.status());
        assertEquals("Kosong (09.30 - 10.00)", wed09PartialMulti.badgeText());
        assertEquals("Terisi: Kelompok 1 & Kelompok 2 \u00b7 09.00 - 09.30", wed09PartialMulti.deskripsi());
    }

    @Test
    void testCustomDurationKelompok_UsesStoredDurationForListConflictAndSave() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        Kelompok kelompok45 = new Kelompok(9, kelasJarkom, (short) 4, (short) 4, "Topik 45 Menit", (short) 45);

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(102)).thenReturn(List.of(kelompok45));
        when(kelompokRepository.findById(9)).thenReturn(Optional.of(kelompok45));
        when(anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(102)).thenReturn(Collections.emptyList());
        when(presentasiRepository.findByKelasIdWithDetails(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByKelas_IdKelas(102)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalBetweenWithDetails("25261", monday, monday.plusDays(4)))
            .thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(eq((short) 1), anyCollection(), eq("25261"))).thenReturn(Collections.emptyList());
        when(pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(eq("25261"), eq(monday), anyCollection())).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalWithDetails("25261", monday)).thenReturn(Collections.emptyList());
        when(kuliahRepository.findByHariAndRuanganAndSemesterWithDetails((short) 1, "Ruang 9122", "25261")).thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(presentasiRepository.findBySemesterAndTanggalAndRuanganWithDetails("25261", monday, "Ruang 9122")).thenReturn(Collections.emptyList());
        when(anggotaKelompokRepository.findByKelompok_IdKelompok(9)).thenReturn(Collections.emptyList());
        when(presentasiRepository.save(any(Presentasi.class))).thenAnswer(inv -> {
            Presentasi p = inv.getArgument(0);
            p.setIdPresentasi(150);
            return p;
        });

        List<KelompokPenjadwalanDTO> groups = penjadwalanService.getKelompokByKelas(102);
        assertEquals(1, groups.size());
        assertEquals(45, groups.get(0).durasiMenit());

        MatriksMingguanResponseDTO matrix = penjadwalanService.getMatriksMingguan(102, 9, monday, "1975031501");
        assertEquals(45, matrix.durasiMenit());

        CekBentrokResponseDTO check = penjadwalanService.cekBentrok(new CekBentrokRequestDTO(
            102, 9, "Ruang 9122", monday.toString(), "09:00", null, "1975031501"
        ));
        assertEquals(45, check.durasiMenit());
        assertEquals("09:45", check.jamSelesai());

        PresentasiTerjadwalDTO saved = penjadwalanService.simpanPresentasi(new SimpanPresentasiRequestDTO(
            102, 9, "Ruang 9122", "Ruang 9122", monday.toString(), "09:00", null, null, null, false, "1975031501"
        ));
        assertEquals(45, saved.durasiMenit());
        assertEquals("09:45", saved.jamSelesai());
    }

    // ---------------------------------------------------------------------
    // Tanpa data karangan: validasi, 404, dan keadaan kosong
    // ---------------------------------------------------------------------

    @Test
    void testDaftarKelasDosenUsesSummaryAndLeavesMissingRoomEmpty() {
        when(dosenDashboardService.getDashboardSummary("1975031501")).thenReturn(new DosenDashboardSummaryDTO(
            "1975031501", "Dr. Budi Santoso", "budi.santoso@unpar.ac.id", "Semester Ganjil 2025/2026",
            List.of(
                new MataKuliahAjarItemDTO(102, "IF3130", "Jaringan Komputer", "B", (short) 3, null, null, null, null),
                new MataKuliahAjarItemDTO(105, "IF2110", "Algoritma dan Struktur Data", "A", (short) 4, "-", null, null, null),
                new MataKuliahAjarItemDTO(105, "IF2110", "Algoritma dan Struktur Data", "A", (short) 4, "Ruang 9013", (short) 1,
                    LocalTime.of(8, 0), LocalTime.of(10, 0))
            )
        ));

        List<KelasPenjadwalanDTO> kelas = penjadwalanService.getDaftarKelasDosen("1975031501");

        assertEquals(2, kelas.size());
        assertEquals(102, kelas.get(0).idKelas());
        assertNull(kelas.get(0).ruanganDefault());
        assertEquals("Dr. Budi Santoso", kelas.get(0).namaDosen());
        assertEquals("budi.santoso@unpar.ac.id", kelas.get(0).emailDosen());
        assertEquals("Ruang 9013", kelas.get(1).ruanganDefault());
    }

    @Test
    void testDaftarKelasDosenIsEmptyWhenLecturerHasNoClasses() {
        when(dosenDashboardService.getDashboardSummary("1975031501")).thenReturn(new DosenDashboardSummaryDTO(
            "1975031501", "Dr. Budi Santoso", null, "Semester Ganjil 2025/2026", Collections.emptyList()
        ));

        assertTrue(penjadwalanService.getDaftarKelasDosen("1975031501").isEmpty());
    }

    @Test
    void testDaftarRuanganComesOnlyFromDatabaseRooms() {
        when(kuliahRepository.findDistinctRuangan()).thenReturn(List.of("Ruang 9013", "-", " "));
        when(ujianRepository.findDistinctRuangan()).thenReturn(List.of("Ruang 9013", "Lab Komputer 1"));
        when(presentasiRepository.findDistinctRuangan()).thenReturn(Collections.emptyList());

        List<RuanganOptionDTO> rooms = penjadwalanService.getDaftarRuangan();

        assertEquals(List.of("Lab Komputer 1", "Ruang 9013"), rooms.stream().map(RuanganOptionDTO::kodeRuangan).toList());
    }

    @Test
    void testKelompokListIsEmptyForClassWithoutGroups() {
        assertTrue(penjadwalanService.getKelompokByKelas(102).isEmpty());
    }

    @Test
    void testWeeklyMatrixRequiresExistingClass() {
        LocalDate monday = LocalDate.of(2026, 10, 5);

        DosenException tanpaKelas = assertThrows(DosenException.class, () ->
            penjadwalanService.getMatriksMingguan(null, null, monday, "1975031501"));
        DosenException tidakAda = assertThrows(DosenException.class, () ->
            penjadwalanService.getMatriksMingguan(999, null, monday, "1975031501"));

        assertEquals(HttpStatus.BAD_REQUEST, tanpaKelas.getStatus());
        assertEquals(HttpStatus.NOT_FOUND, tidakAda.getStatus());
    }

    @Test
    void testWeeklyMatrixForClassWithoutGroupsDoesNotInventAGroupOrRoom() {
        LocalDate monday = LocalDate.of(2026, 10, 5);
        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));

        MatriksMingguanResponseDTO matrix = penjadwalanService.getMatriksMingguan(102, null, monday, "1975031501");

        assertNull(matrix.idKelompok());
        assertEquals(0, matrix.noKelompok());
        assertNull(matrix.ruanganDefault());
        assertEquals("IF3130", matrix.idMatkul());
        assertEquals("IF3130 - Jaringan Komputer (Kelas B)", matrix.namaKelas());
        assertEquals(5, matrix.hariList().size());
        assertEquals(11, matrix.barisList().size());
    }

    @Test
    void testTwoWeekExamAutoDetectionSuppressesLecturesAndLoadsExactDateExams() {
        LocalDate utsWeek1Mon = LocalDate.of(2026, 10, 19);
        LocalDate utsWeek1Fri = LocalDate.of(2026, 10, 23);
        LocalDate utsWeek2Mon = LocalDate.of(2026, 10, 26);
        LocalDate utsWeek2Fri = LocalDate.of(2026, 10, 30);

        Ujian utsAsdWeek1 = new Ujian(1, mkbAsd, "UTS", LocalDate.of(2026, 10, 20),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012");
        Ujian utsJarkomWeek2 = new Ujian(2, mkbJarkom, "UTS", LocalDate.of(2026, 10, 28),
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Ruang 9013");

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasJarkom));
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("25261"));
        when(ujianRepository.findRentangTanggalUjianBySemester("25261")).thenReturn(List.of(
            new Object[]{"UTS", LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 28)},
            new Object[]{"UAS", LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 16)}
        ));
        when(pengawasUjianRepository.findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(
            eq("25261"), eq(utsWeek1Mon), eq(utsWeek1Fri), anyCollection()))
            .thenReturn(List.of(new PengawasUjian(utsAsdWeek1, dosenBudi)));
        when(pengawasUjianRepository.findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(
            eq("25261"), eq(utsWeek2Mon), eq(utsWeek2Fri), anyCollection()))
            .thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalBetweenAndMatkulBukaIds(
            eq("25261"), eq(utsWeek1Mon), eq(utsWeek1Fri), anyCollection()))
            .thenReturn(Collections.emptyList());
        when(ujianRepository.findBySemesterAndTanggalBetweenAndMatkulBukaIds(
            eq("25261"), eq(utsWeek2Mon), eq(utsWeek2Fri), anyCollection()))
            .thenReturn(List.of(utsJarkomWeek2));

        MatriksMingguanResponseDTO w1 = penjadwalanService.getMatriksMingguan(102, null, utsWeek1Mon, "1975031501");
        MatriksMingguanResponseDTO w2 = penjadwalanService.getMatriksMingguan(102, null, utsWeek2Mon, "1975031501");

        assertEquals("UTS", w1.jenisPekan());
        assertEquals("Pekan UTS \u00B7 Minggu 1", w1.labelPekan());
        assertNotNull(w1.perkuliahanStartDate());
        assertEquals("2026-10-19", w1.utsStartDate());
        assertEquals("2026-12-07", w1.uasStartDate());
        assertEquals("BENTROK_DOSEN", w1.barisList().get(1).selList().get(1).status());
        assertEquals("Mengawas Ujian Algoritma dan Struktur Data", w1.barisList().get(1).selList().get(1).deskripsi());

        assertEquals("UTS", w2.jenisPekan());
        assertEquals("Pekan UTS \u00B7 Minggu 2", w2.labelPekan());
        assertEquals("PRIORITAS_KELAS", w2.barisList().get(3).selList().get(2).status());
        assertEquals("Jadwal Ujian Jaringan Komputer", w2.barisList().get(3).selList().get(2).badgeText());

        // Kuliah rutin tidak pernah dipanggil selama pekan UTS Minggu 1 maupun Minggu 2.
        verify(kuliahRepository, never()).findByDosenIdsAndSemesterWithDetails(anyCollection(), eq("25261"));
        verify(kuliahRepository, never()).findByKelasIdsAndSemesterWithDetails(anyCollection(), eq("25261"));
    }

    @Test
    void testSemesterContextOrdersDescAndPastSemesterIsReadOnly() {
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("25261", "26271"));

        SemesterPenjadwalanContextDTO defaultCtx = penjadwalanService.getSemesterContext(null);
        assertEquals("26271", defaultCtx.semesterKode());
        assertEquals("2026/2027 - Ganjil", defaultCtx.semesterLabel());
        assertTrue(defaultCtx.isSemesterTerbaru());
        assertFalse(defaultCtx.readOnly());
        assertEquals(List.of("26271", "25261"), defaultCtx.daftarSemester().stream().map(s -> s.kode()).toList());

        SemesterPenjadwalanContextDTO oldCtx = penjadwalanService.getSemesterContext("25261");
        assertEquals("25261", oldCtx.semesterKode());
        assertFalse(oldCtx.isSemesterTerbaru());
        assertTrue(oldCtx.readOnly());

        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("26271"));
        when(kelompokRepository.findById(1)).thenReturn(Optional.of(kelompok1));

        DosenException saveEx = assertThrows(DosenException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(102, 1, "Ruang 9122", null, "2026-10-05", "08:00", null, 30, null, false, "1975031501")
        ));
        assertEquals(HttpStatus.BAD_REQUEST, saveEx.getStatus());

        Presentasi presLama = new Presentasi(
            7, kelompok1, LocalDate.of(2026, 10, 5), LocalTime.of(8, 0), LocalTime.of(8, 30), "Ruang 9122", false, null
        );
        when(presentasiRepository.findById(7)).thenReturn(Optional.of(presLama));
        DosenException delEx = assertThrows(DosenException.class, () -> penjadwalanService.hapusPresentasi(7));
        assertEquals(HttpStatus.BAD_REQUEST, delEx.getStatus());
        verify(presentasiRepository, never()).deleteById(7);
    }

    @Test
    void testCekBentrokRejectsMissingOrMalformedInput() {
        String nidn = "1975031501";
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(null, 1, "Ruang 9122", "2026-10-05", "08:00", 30, nidn)));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(102, 1, " ", "2026-10-05", "08:00", 30, nidn)));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(102, 1, "Ruang 9122", null, "08:00", 30, nidn)));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(102, 1, "Ruang 9122", "05-10-2026", "08:00", 30, nidn)));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(102, 1, "Ruang 9122", "2026-10-05", null, 30, nidn)));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(102, 1, "Ruang 9122", "2026-10-05", "8 pagi", 30, nidn)));
    }

    @Test
    void testCekBentrokForUnknownClassIsNotFound() {
        DosenException ex = assertThrows(DosenException.class, () -> penjadwalanService.cekBentrok(
            new CekBentrokRequestDTO(999, 1, "Ruang 9122", "2026-10-05", "08:00", 30, "1975031501")));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void testSimpanPresentasiForUnknownGroupIsNotFound() {
        DosenException ex = assertThrows(DosenException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(102, 99, "Ruang 9122", null, "2026-10-05", "08:00", null, 30, null, false, "1975031501")));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verify(presentasiRepository, never()).save(any(Presentasi.class));
    }

    @Test
    void testSimpanPresentasiRejectsWrongClassAndMissingFields() {
        when(kelompokRepository.findById(1)).thenReturn(Optional.of(kelompok1));

        // kelompok 1 milik kelas 102, bukan 105
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(105, 1, "Ruang 9122", null, "2026-10-05", "08:00", null, 30, null, false, "1975031501")));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(102, 1, null, null, "2026-10-05", "08:00", null, 30, null, false, "1975031501")));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(102, 1, "Ruang 9122", null, null, "08:00", null, 30, null, false, "1975031501")));
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.simpanPresentasi(
            new SimpanPresentasiRequestDTO(102, 1, "Ruang 9122", null, "2026-10-05", null, null, 30, null, false, "1975031501")));

        verify(presentasiRepository, never()).save(any(Presentasi.class));
    }

    @Test
    void testHapusPresentasiOnlyDeletesExistingRows() {
        Presentasi pres = new Presentasi(
            7, kelompok1, LocalDate.of(2026, 10, 5), LocalTime.of(8, 0), LocalTime.of(8, 30), "Ruang 9122", false, null
        );
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("25261"));
        when(presentasiRepository.findById(7)).thenReturn(Optional.of(pres));
        when(presentasiRepository.findById(8)).thenReturn(Optional.empty());

        penjadwalanService.hapusPresentasi(7);
        penjadwalanService.hapusPresentasi(8);

        verify(presentasiRepository).deleteById(7);
        verify(presentasiRepository, never()).deleteById(8);
        assertThrows(IllegalArgumentException.class, () -> penjadwalanService.hapusPresentasi(null));
    }
}
