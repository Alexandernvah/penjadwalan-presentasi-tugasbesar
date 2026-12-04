package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.AdminSummaryDTO;
import com.unpar.scheduler.dto.admin.MasterDataPageDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.UjianRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMasterDataServiceTest {

    @Mock
    private EntityManager em;
    @Mock
    private DosenRepository dosenRepository;
    @Mock
    private MahasiswaRepository mahasiswaRepository;
    @Mock
    private MataKuliahRepository mataKuliahRepository;
    @Mock
    private MataKuliahBukaRepository mataKuliahBukaRepository;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private KuliahRepository kuliahRepository;
    @Mock
    private UjianRepository ujianRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private SemesterAkademikResolver semesterAkademikResolver;

    private AdminMasterDataService masterDataService;

    @BeforeEach
    void setUp() {
        masterDataService = new AdminMasterDataService(
            em,
            dosenRepository,
            mahasiswaRepository,
            mataKuliahRepository,
            mataKuliahBukaRepository,
            kelasRepository,
            kuliahRepository,
            ujianRepository,
            pengawasUjianRepository,
            semesterAkademikResolver
        );
    }

    @Test
    void ringkasanWhenNoActiveSemesterReturnsBelumDiinput() {
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of());
        when(semesterAkademikResolver.resolveActiveSemester()).thenReturn(Optional.empty());
        when(dosenRepository.count()).thenReturn(5L);
        when(mahasiswaRepository.count()).thenReturn(9L);
        when(mataKuliahRepository.count()).thenReturn(5L);

        AdminSummaryDTO summary = masterDataService.ringkasan();

        assertNull(summary.kodeSemesterAktif());
        assertEquals("Semester Belum Tersedia", summary.labelSemesterAktif());
        assertEquals(0L, summary.kelasSemesterAktif());
        assertEquals(0L, summary.kuliahSemesterAktif());
        assertEquals(0L, summary.ujianSemesterAktif());
        assertEquals(AdminMasterDataService.STATUS_BELUM_DIINPUT, summary.statusJadwalSemester());
    }

    @Test
    void ringkasanWhenActiveSemesterHasZeroSchedulesReturnsBelumDiinput() {
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("26271"));
        when(semesterAkademikResolver.resolveActiveSemester()).thenReturn(Optional.of("26271"));
        when(kelasRepository.countBySemester("26271")).thenReturn(0L);
        when(kuliahRepository.countBySemester("26271")).thenReturn(0L);
        when(ujianRepository.countBySemester("26271")).thenReturn(0L);

        AdminSummaryDTO summary = masterDataService.ringkasan();

        assertEquals("26271", summary.kodeSemesterAktif());
        assertEquals("Semester Ganjil 2026/2027", summary.labelSemesterAktif());
        assertEquals(AdminMasterDataService.STATUS_BELUM_DIINPUT, summary.statusJadwalSemester());
    }

    @Test
    void ringkasanWhenOnlyKelasAndKuliahExistReturnsSebagian() {
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("26271", "25261"));
        when(semesterAkademikResolver.resolveActiveSemester()).thenReturn(Optional.of("26271"));
        when(kelasRepository.countBySemester("26271")).thenReturn(4L);
        when(kuliahRepository.countBySemester("26271")).thenReturn(6L);
        when(ujianRepository.countBySemester("26271")).thenReturn(0L);

        AdminSummaryDTO summary = masterDataService.ringkasan();

        assertEquals("26271", summary.kodeSemesterAktif());
        assertEquals(4L, summary.kelasSemesterAktif());
        assertEquals(6L, summary.kuliahSemesterAktif());
        assertEquals(0L, summary.ujianSemesterAktif());
        assertEquals(AdminMasterDataService.STATUS_SEBAGIAN, summary.statusJadwalSemester());
    }

    @Test
    void ringkasanWhenKelasKuliahAndUjianAllExistReturnsLengkap() {
        when(mataKuliahBukaRepository.findDistinctSemester()).thenReturn(List.of("26271 "));
        when(semesterAkademikResolver.resolveActiveSemester()).thenReturn(Optional.of("26271"));
        when(dosenRepository.count()).thenReturn(5L);
        when(mahasiswaRepository.count()).thenReturn(9L);
        when(mataKuliahRepository.count()).thenReturn(5L);
        when(kelasRepository.count()).thenReturn(7L);
        when(kuliahRepository.count()).thenReturn(7L);
        when(ujianRepository.count()).thenReturn(10L);
        when(kelasRepository.countBySemester("26271")).thenReturn(4L);
        when(kuliahRepository.countBySemester("26271")).thenReturn(4L);
        when(ujianRepository.countBySemester("26271")).thenReturn(6L);

        AdminSummaryDTO summary = masterDataService.ringkasan();

        assertEquals(List.of("26271"), summary.semesterTersedia());
        assertEquals("26271", summary.kodeSemesterAktif());
        assertEquals("Semester Ganjil 2026/2027", summary.labelSemesterAktif());
        assertEquals(4L, summary.kelasSemesterAktif());
        assertEquals(4L, summary.kuliahSemesterAktif());
        assertEquals(6L, summary.ujianSemesterAktif());
        assertEquals(AdminMasterDataService.STATUS_LENGKAP, summary.statusJadwalSemester());
    }

    @Test
    void daftarKelasAndJadwalExposePrimaryKeysAndRawFieldsInRowMap() {
        Query countQuery = mock(Query.class);
        Query dataQuery = mock(Query.class);
        when(em.createQuery(startsWith("SELECT COUNT(*)"))).thenReturn(countQuery);
        when(em.createQuery(startsWith("SELECT ku.idKuliah"))).thenReturn(dataQuery);
        when(countQuery.setParameter(anyString(), org.mockito.ArgumentMatchers.any())).thenReturn(countQuery);
        when(dataQuery.setParameter(anyString(), org.mockito.ArgumentMatchers.any())).thenReturn(dataQuery);
        when(dataQuery.setFirstResult(anyInt())).thenReturn(dataQuery);
        when(dataQuery.setMaxResults(anyInt())).thenReturn(dataQuery);
        when(countQuery.getSingleResult()).thenReturn(1L);

        Object[] row = new Object[]{
            55, 101, "26271", "IF2110", "Algoritma dan Struktur Data", "A ",
            "1975031501", "Dr. Budi Santoso", (short) 2,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Lab Komputer 1", "KULIAH"
        };
        when(dataQuery.getResultList()).thenReturn(Collections.singletonList(row));

        MasterDataPageDTO page = masterDataService.daftar("jadwal-kuliah", "26271", "", 1, 10);

        assertEquals("jadwal-kuliah", page.jenis());
        assertEquals(1, page.baris().size());
        Map<String, Object> item = page.baris().get(0);
        assertEquals(55, item.get("idKuliah"));
        assertEquals(101, item.get("idKelas"));
        assertEquals("26271", item.get("semesterAkademik"));
        assertEquals("IF2110", item.get("idMatkul"));
        assertEquals("A", item.get("kodeKelas"));
        assertEquals("1975031501", item.get("nomorIndukPengajar"));
        assertEquals((short) 2, item.get("hari"));
        assertEquals("08:00", item.get("jamMulai"));
        assertEquals("10:00", item.get("jamSelesai"));
        assertEquals("Lab Komputer 1", item.get("ruangan"));
        assertEquals("KULIAH", item.get("tipePertemuan"));
    }

    @Test
    void daftarKelasAliasAndJadwalUjianExposeIdsAndRejectInvalidSemester() {
        Query countQuery = mock(Query.class);
        Query kelasQuery = mock(Query.class);
        Query ujianQuery = mock(Query.class);
        when(em.createQuery(startsWith("SELECT COUNT(*)"))).thenReturn(countQuery);
        when(em.createQuery(startsWith("SELECT k.idKelas"))).thenReturn(kelasQuery);
        when(em.createQuery(startsWith("SELECT u.idUjian"))).thenReturn(ujianQuery);
        when(countQuery.getSingleResult()).thenReturn(1L);

        Object[] kelasRow = new Object[]{
            101, 1, "26271", "IF2110", "Algoritma", "1975031501", "Dr. Budi", "A", "1978042002", "Ir. Widodo", (short) 4
        };
        when(kelasQuery.getResultList()).thenReturn(Collections.singletonList(kelasRow));

        MasterDataPageDTO kelasPage = masterDataService.daftar("kelas", "26271", null, 1, 10);
        assertEquals("kelas", kelasPage.jenis());
        assertEquals(101, kelasPage.baris().get(0).get("idKelas"));
        assertEquals((short) 4, kelasPage.baris().get(0).get("sks"));
        assertEquals("1975031501", kelasPage.baris().get(0).get("nomorIndukKoordinator"));
        assertEquals("1978042002", kelasPage.baris().get(0).get("nomorIndukPenanggungJawab"));

        Object[] ujianRow = new Object[]{
            9, 1, "26271", "IF2110", "Algoritma", "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012"
        };
        Ujian ujianEntity = new Ujian(9, null, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012");
        Dosen pengawas1 = new Dosen("1975031501", "Dr. Budi Santoso", null);
        when(ujianQuery.getResultList()).thenReturn(Collections.singletonList(ujianRow));
        when(pengawasUjianRepository.findByUjianIdsWithDosen(List.of(9)))
            .thenReturn(List.of(new PengawasUjian(ujianEntity, pengawas1)));

        MasterDataPageDTO ujianPage = masterDataService.daftar("jadwal-ujian", "26271", null, 1, 10);
        assertEquals(9, ujianPage.baris().get(0).get("idUjian"));
        assertEquals("UTS", ujianPage.baris().get(0).get("jenisUjian"));
        assertEquals("2026-10-19", ujianPage.baris().get(0).get("tanggal"));
        assertEquals("1975031501", ujianPage.baris().get(0).get("pengawas1Nidn"));
        assertEquals("Dr. Budi Santoso", ujianPage.baris().get(0).get("pengawas1Nama"));
        assertNull(ujianPage.baris().get(0).get("pengawas2Nidn"));

        AdminException badSemester = assertThrows(
            AdminException.class,
            () -> masterDataService.daftar("kelas", "2026A", null, 1, 10)
        );
        assertEquals(HttpStatus.BAD_REQUEST, badSemester.getStatus());

        masterDataService.daftar("kelas", " 26271 ", "  Widodo  ", 1, 10);
        org.mockito.Mockito.verify(kelasQuery, org.mockito.Mockito.times(2)).setParameter("semester", "26271");
        org.mockito.Mockito.verify(kelasQuery).setParameter("q", "%widodo%");
    }

    @Test
    void daftarMataKuliahBukaListsKoordinatorPerMataKuliahBukaWithoutKelas() {
        Query countQuery = mock(Query.class);
        Query mkbQuery = mock(Query.class);
        when(em.createQuery(startsWith("SELECT COUNT(*)"))).thenReturn(countQuery);
        when(em.createQuery(startsWith("SELECT mkb.idMatkulBuka"))).thenReturn(mkbQuery);
        when(countQuery.getSingleResult()).thenReturn(1L);

        Object[] row = new Object[]{
            11, "26271", "IF2110 ", "Algoritma dan Struktur Data", (short) 4, "1975031501", "Dr. Budi Santoso"
        };
        when(mkbQuery.getResultList()).thenReturn(Collections.singletonList(row));

        MasterDataPageDTO page = masterDataService.daftar("mata-kuliah-buka", " 26271 ", null, 1, 10);

        assertEquals("mata-kuliah-buka", page.jenis());
        Map<String, Object> item = page.baris().get(0);
        assertEquals(11, item.get("idMatkulBuka"));
        assertEquals("26271", item.get("semesterAkademik"));
        assertEquals("IF2110", item.get("idMatkul"));
        assertEquals("Algoritma dan Struktur Data", item.get("namaMatkul"));
        assertEquals("1975031501", item.get("nomorIndukKoordinator"));
        assertEquals("Dr. Budi Santoso", item.get("namaKoordinator"));
        assertNull(item.get("kodeKelas"));
        assertNull(item.get("nomorIndukPenanggungJawab"));
        org.mockito.Mockito.verify(mkbQuery).setParameter("semester", "26271");
    }

    @Test
    void daftarMataKuliahCanFilterByPenggunaanAndRejectsUnknownValue() {
        Query countQuery = mock(Query.class);
        Query isiQuery = mock(Query.class);
        java.util.List<String> jpql = new java.util.ArrayList<>();
        when(em.createQuery(anyString())).thenAnswer(inv -> {
            String teks = inv.getArgument(0);
            jpql.add(teks);
            return teks.startsWith("SELECT COUNT(*)") ? countQuery : isiQuery;
        });
        when(countQuery.getSingleResult()).thenReturn(0L);
        when(isiQuery.getResultList()).thenReturn(Collections.emptyList());

        masterDataService.daftar("mata-kuliah", null, null, 1, 10, "terpakai");
        assertTrue(jpql.get(0).contains(" AND EXISTS (SELECT 1 FROM MataKuliahBuka"), jpql.get(0));
        assertTrue(!jpql.get(0).contains("NOT EXISTS"));

        jpql.clear();
        masterDataService.daftar("mata-kuliah", null, null, 1, 10, " Belum-Terpakai ");
        assertTrue(jpql.get(0).contains(" AND NOT EXISTS (SELECT 1 FROM MataKuliahBuka"), jpql.get(0));

        jpql.clear();
        masterDataService.daftar("mata-kuliah", null, null, 1, 10, null);
        assertTrue(!jpql.get(0).contains("EXISTS"), jpql.get(0));

        // Filter hanya berlaku untuk daftar mata kuliah master; jenis lain mengabaikannya.
        jpql.clear();
        masterDataService.daftar("dosen", null, null, 1, 10, "terpakai");
        assertTrue(!jpql.get(0).contains("EXISTS"), jpql.get(0));

        AdminException salah = assertThrows(
            AdminException.class,
            () -> masterDataService.daftar("mata-kuliah", null, null, 1, 10, "setengah")
        );
        assertEquals(HttpStatus.BAD_REQUEST, salah.getStatus());
    }
}
