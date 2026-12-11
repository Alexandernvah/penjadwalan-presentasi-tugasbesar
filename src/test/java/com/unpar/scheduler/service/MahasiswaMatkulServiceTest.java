package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.mahasiswa.KelasTersediaDTO;
import com.unpar.scheduler.dto.mahasiswa.MatkulMahasiswaResponseDTO;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MahasiswaMatkulServiceTest {

    private static final String SEMESTER_LAMA = "26271";
    private static final String SEMESTER_TERBARU = "27282";
    private static final String NPM = "6182201001";

    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private PesertaKelasRepository pesertaKelasRepository;
    @Mock
    private MahasiswaRepository mahasiswaRepository;
    @Mock
    private KuliahRepository kuliahRepository;

    private MahasiswaMatkulService service;
    private Mahasiswa mahasiswa;
    private Dosen penanggungJawab;
    private Dosen koordinator;
    private MataKuliahBuka algoritmaBukaLama;
    private MataKuliahBuka algoritmaBukaBaru;
    private MataKuliahBuka jaringanBukaBaru;
    private Kelas algoritmaLamaA;
    private Kelas algoritmaBaruA;
    private Kelas algoritmaBaruB;
    private Kelas jaringanBaruA;

    @BeforeEach
    void setUp() {
        service = new MahasiswaMatkulService(
            kelasRepository,
            pesertaKelasRepository,
            mahasiswaRepository,
            new NamaDosenPengajarResolver(kuliahRepository)
        );
        mahasiswa = new Mahasiswa(NPM, "Andi Pratama", new Akun());
        penanggungJawab = new Dosen("1975031501", "Dr. Budi Santoso", new Akun());
        koordinator = new Dosen("1980010101", "Dr. Citra Lestari", new Akun());

        MataKuliah algoritma = new MataKuliah("IF2110", "Algoritma dan Struktur Data", Short.valueOf("3"));
        MataKuliah jaringan = new MataKuliah("IF3130", "Jaringan Komputer", Short.valueOf("3"));

        algoritmaBukaLama = new MataKuliahBuka(1, algoritma, SEMESTER_LAMA, koordinator);
        algoritmaBukaBaru = new MataKuliahBuka(11, algoritma, SEMESTER_TERBARU, koordinator);
        jaringanBukaBaru = new MataKuliahBuka(12, jaringan, SEMESTER_TERBARU, koordinator);

        algoritmaLamaA = new Kelas(101, algoritmaBukaLama, "A", penanggungJawab);
        algoritmaBaruA = new Kelas(201, algoritmaBukaBaru, "A", penanggungJawab);
        algoritmaBaruB = new Kelas(202, algoritmaBukaBaru, "B", null);
        jaringanBaruA = new Kelas(301, jaringanBukaBaru, "A", null);
    }

    @Test
    void studentWithOldSemesterEnrollmentIsUnlockedAndSeesOnlyNewestSemesterCourses() {
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(" " + SEMESTER_TERBARU + " "));
        when(kelasRepository.findBySemester(SEMESTER_TERBARU)).thenReturn(List.of(algoritmaBaruA, algoritmaBaruB, jaringanBaruA));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());
        when(kuliahRepository.findByKelasIdsWithDetails(any())).thenReturn(List.of());

        MatkulMahasiswaResponseDTO response = service.getMatkulTersedia(mahasiswa);

        assertEquals("Andi Pratama", response.namaMahasiswa());
        assertEquals("Semester Genap 2027/2028", response.semesterAkademikLabel());
        assertFalse(response.sudahTerkunci());
        assertEquals(List.of("IF2110", "IF3130"), response.daftarMataKuliah().stream().map(m -> m.kodeMatkul()).toList());
        assertEquals(List.of(201, 202), response.daftarMataKuliah().get(0).daftarKelas().stream().map(KelasTersediaDTO::idKelas).toList());
        assertEquals(List.of(301), response.daftarMataKuliah().get(1).daftarKelas().stream().map(KelasTersediaDTO::idKelas).toList());
        verify(pesertaKelasRepository, never()).findLatestSemesterByMahasiswaNpm(any());
        verify(kelasRepository, never()).findBySemester(SEMESTER_LAMA);
    }

    @Test
    void teacherNameFallsBackFromResponsiblePersonToLectureTeacherToCoordinator() {
        Dosen pengajarKuliah = new Dosen("1990020202", "Dr. Dewi Anggraini", new Akun());
        Kuliah kuliahB = new Kuliah(1, algoritmaBaruB, pengajarKuliah, Short.valueOf("1"), LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9013", "KULIAH");
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER_TERBARU));
        when(kelasRepository.findBySemester(SEMESTER_TERBARU)).thenReturn(List.of(algoritmaBaruA, algoritmaBaruB, jaringanBaruA));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());
        when(kuliahRepository.findByKelasIdsWithDetails(any())).thenReturn(List.of(kuliahB));

        List<KelasTersediaDTO> algoritma = service.getMatkulTersedia(mahasiswa).daftarMataKuliah().get(0).daftarKelas();
        List<KelasTersediaDTO> jaringan = service.getMatkulTersedia(mahasiswa).daftarMataKuliah().get(1).daftarKelas();

        assertEquals("Dr. Budi Santoso", algoritma.get(0).namaDosenPengajar());
        assertEquals("Dr. Dewi Anggraini", algoritma.get(1).namaDosenPengajar());
        assertEquals("Dr. Citra Lestari", jaringan.get(0).namaDosenPengajar());
    }

    @Test
    void getMatkulTersediaMarksChosenClassesWhenAlreadyLockedInNewestSemester() {
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER_TERBARU));
        when(kelasRepository.findBySemester(SEMESTER_TERBARU)).thenReturn(List.of(algoritmaBaruA, algoritmaBaruB));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU))
            .thenReturn(List.of(new PesertaKelas(1, mahasiswa, algoritmaBaruB)));

        MatkulMahasiswaResponseDTO response = service.getMatkulTersedia(mahasiswa);

        assertTrue(response.sudahTerkunci());
        List<KelasTersediaDTO> kelas = response.daftarMataKuliah().get(0).daftarKelas();
        assertFalse(kelas.get(0).dipilih());
        assertTrue(kelas.get(1).dipilih());
    }

    @Test
    void simpanMatkulInNewestSemesterPreservesOldEnrollmentsAndLocksNewestSemester() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU))
            .thenReturn(List.of(), List.of(new PesertaKelas(10, mahasiswa, algoritmaBaruA), new PesertaKelas(11, mahasiswa, jaringanBaruA)));
        when(kelasRepository.findByIdsAndSemesterWithDetails(eq(Set.of(201, 301)), eq(SEMESTER_TERBARU)))
            .thenReturn(List.of(algoritmaBaruA, jaringanBaruA));
        when(kelasRepository.findBySemester(SEMESTER_TERBARU)).thenReturn(List.of(algoritmaBaruA, jaringanBaruA));

        MatkulMahasiswaResponseDTO response = service.simpanMatkul(mahasiswa, List.of(201, 301));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<PesertaKelas>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(pesertaKelasRepository).saveAll(saved.capture());
        verify(pesertaKelasRepository, never()).delete(any());
        verify(pesertaKelasRepository, never()).deleteAll();
        verify(pesertaKelasRepository, never()).deleteAll(anyIterable());
        verify(pesertaKelasRepository, never()).deleteById(any());
        assertEquals(
            List.of(201, 301),
            java.util.stream.StreamSupport.stream(saved.getValue().spliterator(), false)
                .map(peserta -> peserta.getKelas().getIdKelas())
                .toList()
        );
        assertTrue(response.sudahTerkunci());
    }

    @Test
    void simpanMatkulRejectsClassFromOlderSemesterWhenNewestSemesterIsActive() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());
        when(kelasRepository.findByIdsAndSemesterWithDetails(eq(Set.of(algoritmaLamaA.getIdKelas())), eq(SEMESTER_TERBARU)))
            .thenReturn(List.of());

        MahasiswaException error = assertThrows(
            MahasiswaException.class,
            () -> service.simpanMatkul(mahasiswa, List.of(algoritmaLamaA.getIdKelas()))
        );

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(pesertaKelasRepository, never()).saveAll(any());
    }

    @Test
    void simpanMatkulRejectsResubmissionWhenAlreadyLockedInNewestSemester() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU))
            .thenReturn(List.of(new PesertaKelas(10, mahasiswa, algoritmaBaruA)));

        MahasiswaException error = assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, List.of(301)));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(pesertaKelasRepository, never()).saveAll(any());
    }

    @Test
    void simpanMatkulRejectsEmptySelection() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, List.of())).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, null)).getStatus());
        verify(pesertaKelasRepository, never()).saveAll(any());
    }

    @Test
    void simpanMatkulRejectsTwoClassesOfTheSameCourse() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());
        when(kelasRepository.findByIdsAndSemesterWithDetails(eq(Set.of(201, 202)), eq(SEMESTER_TERBARU)))
            .thenReturn(List.of(algoritmaBaruA, algoritmaBaruB));

        MahasiswaException error = assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, List.of(201, 202)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(pesertaKelasRepository, never()).saveAll(any());
    }

    @Test
    void simpanMatkulRejectsDuplicateAndUnknownClassIds() {
        stubSimpanPreconditions();
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, SEMESTER_TERBARU)).thenReturn(List.of());
        when(kelasRepository.findByIdsAndSemesterWithDetails(eq(Set.of(201, 999)), eq(SEMESTER_TERBARU)))
            .thenReturn(List.of(algoritmaBaruA));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, List.of(201, 201))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MahasiswaException.class, () -> service.simpanMatkul(mahasiswa, List.of(201, 999))).getStatus());
        verify(pesertaKelasRepository, never()).saveAll(any());
    }

    @Test
    void getMatkulTersediaFormatsDynamicAcademicSemesterAndHandlesEmptyTable() {
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of("20272"));
        when(kelasRepository.findBySemester("20272")).thenReturn(List.of());
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails(NPM, "20272")).thenReturn(List.of());

        MatkulMahasiswaResponseDTO activeResponse = service.getMatkulTersedia(mahasiswa);
        assertEquals("Semester Genap 2027/2028", activeResponse.semesterAkademikLabel());

        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.empty());
        MatkulMahasiswaResponseDTO emptyResponse = service.getMatkulTersedia(mahasiswa);
        assertEquals("Semester Belum Tersedia", emptyResponse.semesterAkademikLabel());
        assertTrue(emptyResponse.daftarMataKuliah().isEmpty());
    }

    private void stubSimpanPreconditions() {
        when(kelasRepository.findLatestSemesterOverall()).thenReturn(Optional.of(SEMESTER_TERBARU));
        when(mahasiswaRepository.findByNpmForUpdate(NPM)).thenReturn(Optional.of(mahasiswa));
    }
}
