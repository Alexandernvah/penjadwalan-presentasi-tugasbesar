package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.BukaMataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.BukaMataKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.DosenAdminDTO;
import com.unpar.scheduler.dto.admin.DosenRequestDTO;
import com.unpar.scheduler.dto.admin.JadwalKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.JadwalMatriksAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianRequestDTO;
import com.unpar.scheduler.dto.admin.KelasAdminDTO;
import com.unpar.scheduler.dto.admin.KelasRequestDTO;
import com.unpar.scheduler.dto.admin.KelasUbahRequestDTO;
import com.unpar.scheduler.dto.admin.MataKuliahBukaAdminDTO;
import com.unpar.scheduler.dto.admin.UbahMataKuliahBukaRequestDTO;
import com.unpar.scheduler.dto.admin.MahasiswaAdminDTO;
import com.unpar.scheduler.dto.admin.MahasiswaRequestDTO;
import com.unpar.scheduler.dto.admin.MataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.MataKuliahPenggunaanDTO;
import com.unpar.scheduler.dto.admin.MataKuliahRequestDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KelompokRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.UjianRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCrudAndJadwalServiceTest {

    @Mock
    private AkunRepository akunRepository;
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
    private PesertaKelasRepository pesertaKelasRepository;
    @Mock
    private KelompokRepository kelompokRepository;
    @Mock
    private AnggotaKelompokRepository anggotaKelompokRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private SemesterAkademikResolver semesterAkademikResolver;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AdminDosenService dosenService;
    private AdminMahasiswaService mahasiswaService;
    private AdminMataKuliahService mataKuliahService;
    private AdminJadwalService jadwalService;

    @BeforeEach
    void setUp() {
        dosenService = new AdminDosenService(
            dosenRepository,
            akunRepository,
            mataKuliahBukaRepository,
            kelasRepository,
            kuliahRepository,
            pengawasUjianRepository,
            passwordEncoder
        );
        mahasiswaService = new AdminMahasiswaService(
            mahasiswaRepository,
            akunRepository,
            pesertaKelasRepository,
            anggotaKelompokRepository,
            passwordEncoder
        );
        mataKuliahService = new AdminMataKuliahService(mataKuliahRepository, mataKuliahBukaRepository);
        jadwalService = new AdminJadwalService(
            mataKuliahRepository,
            mataKuliahBukaRepository,
            dosenRepository,
            kelasRepository,
            kuliahRepository,
            ujianRepository,
            pesertaKelasRepository,
            kelompokRepository,
            pengawasUjianRepository,
            semesterAkademikResolver
        );
    }

    @Test
    void dosenCrudCreatesDefaultBcryptPasswordRejectsDuplicatesAndGuardsDelete() {
        when(dosenRepository.findByIdWithAkun("1975031501")).thenReturn(Optional.empty());
        when(akunRepository.findByEmailIgnoreCase("budi.santoso@unpar.ac.id")).thenReturn(Optional.empty());
        when(akunRepository.save(any(Akun.class))).thenAnswer(inv -> {
            Akun a = inv.getArgument(0);
            a.setIdAkun(10);
            return a;
        });
        when(dosenRepository.save(any(Dosen.class))).thenAnswer(inv -> inv.getArgument(0));

        DosenAdminDTO created = dosenService.tambah(
            new DosenRequestDTO(" 1975031501 ", "Dr. Budi Santoso", "Budi.Santoso@unpar.ac.id", "   ", null)
        );

        assertEquals("1975031501", created.nomorIndukDosen());
        assertEquals("budi.santoso@unpar.ac.id", created.email());
        assertTrue(created.aktif());

        ArgumentCaptor<Akun> akunCaptor = ArgumentCaptor.forClass(Akun.class);
        verify(akunRepository).save(akunCaptor.capture());
        assertEquals(Role.DOSEN, akunCaptor.getValue().getRole());
        assertTrue(passwordEncoder.matches("1975031501", akunCaptor.getValue().getPassword()));

        Akun existingAkun = new Akun(10, "budi.santoso@unpar.ac.id", "hash", Role.DOSEN, true);
        Dosen existingDosen = new Dosen("1975031501", "Dr. Budi Santoso", existingAkun);
        when(dosenRepository.findByIdWithAkun("1975031501")).thenReturn(Optional.of(existingDosen));

        AdminException duplicateNid = assertThrows(
            AdminException.class,
            () -> dosenService.tambah(new DosenRequestDTO("1975031501", "Lain", "lain@unpar.ac.id", null, true))
        );
        assertEquals(HttpStatus.CONFLICT, duplicateNid.getStatus());

        when(akunRepository.findByEmailIgnoreCase("budi.baru@unpar.ac.id")).thenReturn(Optional.empty());
        DosenAdminDTO updated = dosenService.ubah(
            "1975031501",
            new DosenRequestDTO(null, "Prof. Budi Santoso", "budi.baru@unpar.ac.id", "rahasiaBaru", false)
        );
        assertEquals("Prof. Budi Santoso", updated.nama());
        assertEquals("budi.baru@unpar.ac.id", updated.email());
        assertFalse(updated.aktif());
        assertTrue(passwordEncoder.matches("rahasiaBaru", existingAkun.getPassword()));

        when(kuliahRepository.existsByDosenPengajar_NomorIndukDosen("1975031501")).thenReturn(true);
        AdminException deleteBlocked = assertThrows(AdminException.class, () -> dosenService.hapus("1975031501"));
        assertEquals(HttpStatus.CONFLICT, deleteBlocked.getStatus());
        verify(dosenRepository, never()).delete(any());

        when(kuliahRepository.existsByDosenPengajar_NomorIndukDosen("1975031501")).thenReturn(false);
        dosenService.hapus("1975031501");
        verify(dosenRepository).delete(existingDosen);
        verify(akunRepository).delete(existingAkun);
    }

    @Test
    void mahasiswaAndMataKuliahCrudHandleDuplicateEmailAndDeleteGuards() {
        when(mahasiswaRepository.findByIdWithAkun("6182201001")).thenReturn(Optional.empty());
        when(akunRepository.findByEmailIgnoreCase("6182201001@student.unpar.ac.id")).thenReturn(Optional.empty());
        when(akunRepository.save(any(Akun.class))).thenAnswer(inv -> {
            Akun a = inv.getArgument(0);
            a.setIdAkun(20);
            return a;
        });
        when(mahasiswaRepository.save(any(Mahasiswa.class))).thenAnswer(inv -> inv.getArgument(0));

        MahasiswaAdminDTO mhs = mahasiswaService.tambah(
            new MahasiswaRequestDTO("6182201001", "Dimas Pratama", "6182201001@student.unpar.ac.id", null, null)
        );
        assertEquals("6182201001", mhs.npm());
        assertTrue(mhs.aktif());

        Akun akunMhs = new Akun(20, "6182201001@student.unpar.ac.id", "hash", Role.MAHASISWA, true);
        Mahasiswa existingMhs = new Mahasiswa("6182201001", "Dimas Pratama", akunMhs);
        when(mahasiswaRepository.findByIdWithAkun("6182201001")).thenReturn(Optional.of(existingMhs));
        when(akunRepository.findByEmailIgnoreCase("dipakai@unpar.ac.id"))
            .thenReturn(Optional.of(new Akun(99, "dipakai@unpar.ac.id", "hash", Role.DOSEN, true)));

        AdminException emailConflict = assertThrows(
            AdminException.class,
            () -> mahasiswaService.ubah("6182201001", new MahasiswaRequestDTO(null, "Dimas", "dipakai@unpar.ac.id", null, true))
        );
        assertEquals(HttpStatus.CONFLICT, emailConflict.getStatus());

        when(pesertaKelasRepository.existsByMahasiswa_Npm("6182201001")).thenReturn(true);
        assertThrows(AdminException.class, () -> mahasiswaService.hapus("6182201001"));

        when(mataKuliahRepository.existsById("IF2250")).thenReturn(false);
        when(mataKuliahRepository.save(any(MataKuliah.class))).thenAnswer(inv -> inv.getArgument(0));
        MataKuliahAdminDTO mk = mataKuliahService.tambah(new MataKuliahRequestDTO("if2250", "Rekayasa Perangkat Lunak", 3));
        assertEquals("IF2250", mk.idMatkul());
        assertEquals((short) 3, mk.sks());

        MataKuliah existingMk = new MataKuliah("IF2250", "Rekayasa Perangkat Lunak", (short) 3);
        when(mataKuliahRepository.findById("IF2250")).thenReturn(Optional.of(existingMk));
        when(mataKuliahBukaRepository.findDistinctSemesterByIdMatkul("IF2250")).thenReturn(List.of("26271", "26272"));
        AdminException mkBlocked = assertThrows(AdminException.class, () -> mataKuliahService.hapus("if2250"));
        assertEquals(HttpStatus.CONFLICT, mkBlocked.getStatus());
        // Pesan menyebut semester pemakai supaya admin tahu mata kuliah buka mana yang harus dihapus lebih dulu.
        assertTrue(mkBlocked.getMessage().contains("2026/2027"));
        assertTrue(mkBlocked.getMessage().contains("Ganjil"));
        assertTrue(mkBlocked.getMessage().contains("Genap"));
        verify(mataKuliahRepository, never()).delete(any(MataKuliah.class));
    }

    @Test
    void mataKuliahMasterEditChangesNameAndSksOnlyAndDeleteIsAllowedWhenNeverOpened() {
        MataKuliah mk = new MataKuliah("IF2250", "Rekayasa Perangkat Lunak", (short) 3);
        when(mataKuliahRepository.findById("IF2250")).thenReturn(Optional.of(mk));
        when(mataKuliahRepository.save(any(MataKuliah.class))).thenAnswer(inv -> inv.getArgument(0));

        MataKuliahAdminDTO diubah = mataKuliahService.ubah("if2250", new MataKuliahRequestDTO("IF9999", "Rekayasa Perangkat Lunak Lanjut", 4));
        assertEquals("IF2250", diubah.idMatkul());
        assertEquals("Rekayasa Perangkat Lunak Lanjut", diubah.nama());
        assertEquals((short) 4, diubah.sks());

        when(mataKuliahBukaRepository.findDistinctSemesterByIdMatkul("IF2250")).thenReturn(List.of());
        mataKuliahService.hapus("IF2250");
        verify(mataKuliahRepository).delete(mk);
    }

    @Test
    void mataKuliahPenggunaanListsSemestersNewestFirstAndRejectsUnknownCode() {
        when(mataKuliahRepository.existsById("IF2250")).thenReturn(true);
        when(mataKuliahBukaRepository.findDistinctSemesterByIdMatkul("IF2250"))
            .thenReturn(List.of("25261", "26271", "25262"));

        MataKuliahPenggunaanDTO penggunaan = mataKuliahService.penggunaan("if2250");
        assertEquals("IF2250", penggunaan.idMatkul());
        assertEquals(List.of("26271", "25262", "25261"), penggunaan.semester());

        when(mataKuliahRepository.existsById("IF0000")).thenReturn(false);
        AdminException missing = assertThrows(AdminException.class, () -> mataKuliahService.penggunaan("IF0000"));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatus());
    }

    @Test
    void kelasCrudCreatesOrCleansUpMataKuliahBukaAndGuardsEnrolledClasses() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen koordinator = new Dosen("1975031501", "Dr. Budi Santoso", null);
        when(mataKuliahRepository.findById("IF2110")).thenReturn(Optional.of(mk));
        when(dosenRepository.findByNomorIndukDosen("1975031501")).thenReturn(Optional.of(koordinator));
        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF2110", "26271")).thenReturn(Optional.empty());
        when(mataKuliahBukaRepository.save(any(MataKuliahBuka.class))).thenAnswer(inv -> {
            MataKuliahBuka mkb = inv.getArgument(0);
            mkb.setIdMatkulBuka(1);
            return mkb;
        });
        when(kelasRepository.save(any(Kelas.class))).thenAnswer(inv -> {
            Kelas k = inv.getArgument(0);
            k.setIdKelas(101);
            return k;
        });

        KelasAdminDTO created = jadwalService.tambahKelas(
            new KelasRequestDTO("26271", "if2110", "1975031501", "a", null)
        );
        assertEquals(101, created.idKelas());
        assertEquals(4, created.sks());
        assertEquals("A", created.kodeKelas());
        assertNull(created.nomorIndukPenanggungJawab());

        when(mataKuliahRepository.findById("IF4100")).thenReturn(Optional.empty());
        when(mataKuliahRepository.save(any(MataKuliah.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF4100", "26271")).thenReturn(Optional.empty());
        KelasAdminDTO autoCreatedMk = jadwalService.tambahKelas(
            new KelasRequestDTO("26271", "if4100", "1975031501", "A", null, "Topik Khusus", 3)
        );
        assertEquals("IF4100", autoCreatedMk.idMatkul());
        assertEquals("Topik Khusus", autoCreatedMk.namaMatkul());
        assertEquals(3, autoCreatedMk.sks());

        MataKuliahBuka mkb = new MataKuliahBuka(1, mk, "26271", koordinator);
        Kelas kelas = new Kelas(101, mkb, "A", koordinator);
        when(kelasRepository.findByIdWithDetails(101)).thenReturn(Optional.of(kelas));
        // Edit kelas hanya mengubah kode kelas dan pemegang kelas; kosong = koordinator. Data matkul tidak tersentuh.
        KelasAdminDTO updatedKelas = jadwalService.ubahKelas(101, new KelasUbahRequestDTO("b", null));
        assertEquals("Algoritma dan Struktur Data", updatedKelas.namaMatkul());
        assertEquals(4, updatedKelas.sks());
        assertEquals("B", updatedKelas.kodeKelas());
        assertEquals("1975031501", updatedKelas.nomorIndukPenanggungJawab());
        assertEquals("1975031501", updatedKelas.nomorIndukKoordinator());

        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF2110", "26271")).thenReturn(Optional.of(mkb));
        when(kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCase(1, "B")).thenReturn(true);
        assertThrows(
            AdminException.class,
            () -> jadwalService.tambahKelas(new KelasRequestDTO("26271", "IF2110", "1975031501", "B", null))
        );

        when(kelasRepository.findByIdWithDetails(101)).thenReturn(Optional.of(kelas));
        when(kelompokRepository.existsByKelas_IdKelas(101)).thenReturn(true);
        assertThrows(AdminException.class, () -> jadwalService.hapusKelas(101));

        when(kelompokRepository.existsByKelas_IdKelas(101)).thenReturn(false);
        when(pesertaKelasRepository.existsByKelas_IdKelas(101)).thenReturn(false);
        when(kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndIdKelasNot(1, 101)).thenReturn(false);
        when(ujianRepository.existsByMataKuliahBuka_IdMatkulBuka(1)).thenReturn(false);

        jadwalService.hapusKelas(101);
        verify(kuliahRepository).deleteByKelas_IdKelas(101);
        verify(kelasRepository).delete(kelas);
        verify(mataKuliahBukaRepository).delete(mkb);
    }

    @Test
    void hapusMataKuliahBukaDeletesOpenedCourseAndRejectsMissingId() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma", (short) 4);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        MataKuliahBuka mkb = new MataKuliahBuka(1, mk, "26271", dosenBudi);
        when(mataKuliahBukaRepository.findByIdWithDetails(1)).thenReturn(Optional.of(mkb));
        when(mataKuliahBukaRepository.findByIdWithDetails(99)).thenReturn(Optional.empty());

        assertThrows(AdminException.class, () -> jadwalService.hapusMataKuliahBuka(null));
        assertThrows(AdminException.class, () -> jadwalService.hapusMataKuliahBuka(99));
        verify(mataKuliahBukaRepository, never()).delete(any(MataKuliahBuka.class));

        jadwalService.hapusMataKuliahBuka(1);
        verify(mataKuliahBukaRepository).delete(mkb);
    }

    @Test
    void ubahKelasChangesOnlyCodeAndHolderAndRejectsDuplicateCodeOrUnknownDosen() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen siti = new Dosen("1980061202", "Dr. Siti Rahmawati", null);
        MataKuliahBuka mkb = new MataKuliahBuka(1, mk, "26271", budi);
        Kelas kelas = new Kelas(101, mkb, "A", budi);
        when(kelasRepository.findByIdWithDetails(101)).thenReturn(Optional.of(kelas));
        when(dosenRepository.findByNomorIndukDosen("1980061202")).thenReturn(Optional.of(siti));
        when(dosenRepository.findByNomorIndukDosen("9999999999")).thenReturn(Optional.empty());
        when(kelasRepository.save(any(Kelas.class))).thenAnswer(inv -> inv.getArgument(0));

        KelasAdminDTO hasil = jadwalService.ubahKelas(101, new KelasUbahRequestDTO("c", "1980061202"));
        assertEquals("C", hasil.kodeKelas());
        assertEquals("1980061202", hasil.nomorIndukPenanggungJawab());
        assertEquals("1975031501", hasil.nomorIndukKoordinator());
        verify(mataKuliahBukaRepository, never()).save(any(MataKuliahBuka.class));

        when(kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCaseAndIdKelasNot(1, "B", 101))
            .thenReturn(true);
        AdminException duplikat = assertThrows(
            AdminException.class, () -> jadwalService.ubahKelas(101, new KelasUbahRequestDTO("B", null))
        );
        assertEquals(HttpStatus.CONFLICT, duplikat.getStatus());
        AdminException dosenHilang = assertThrows(
            AdminException.class, () -> jadwalService.ubahKelas(101, new KelasUbahRequestDTO("D", "9999999999"))
        );
        assertEquals(HttpStatus.NOT_FOUND, dosenHilang.getStatus());
        assertThrows(AdminException.class, () -> jadwalService.ubahKelas(101, new KelasUbahRequestDTO(" ", null)));
    }

    @Test
    void ubahMataKuliahBukaReplacesCoordinatorOnly() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen widodo = new Dosen("1978042002", "Ir. Widodo", null);
        MataKuliahBuka mkb = new MataKuliahBuka(5, mk, "26271", budi);
        Kelas kelasA = new Kelas(101, mkb, "A", budi);
        when(mataKuliahBukaRepository.findByIdWithDetails(5)).thenReturn(Optional.of(mkb));
        when(mataKuliahBukaRepository.findByIdWithDetails(99)).thenReturn(Optional.empty());
        when(dosenRepository.findByNomorIndukDosen("1978042002")).thenReturn(Optional.of(widodo));
        when(mataKuliahBukaRepository.save(any(MataKuliahBuka.class))).thenAnswer(inv -> inv.getArgument(0));

        MataKuliahBukaAdminDTO hasil = jadwalService.ubahMataKuliahBuka(5, new UbahMataKuliahBukaRequestDTO("1978042002"));

        assertEquals("1978042002", hasil.nomorIndukKoordinator());
        assertEquals("Ir. Widodo", hasil.namaKoordinator());
        assertEquals("26271", hasil.semesterAkademik());
        assertEquals("IF2110", hasil.idMatkul());
        assertEquals("1978042002", mkb.getKoordinator().getNomorIndukDosen());
        assertEquals("1975031501", kelasA.getPenanggungJawab().getNomorIndukDosen());

        assertThrows(AdminException.class, () -> jadwalService.ubahMataKuliahBuka(null, new UbahMataKuliahBukaRequestDTO("1978042002")));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
            AdminException.class, () -> jadwalService.ubahMataKuliahBuka(99, new UbahMataKuliahBukaRequestDTO("1978042002"))
        ).getStatus());
        assertThrows(AdminException.class, () -> jadwalService.ubahMataKuliahBuka(5, new UbahMataKuliahBukaRequestDTO(null)));
    }

    @Test
    void bukaMataKuliahCreatesClassesWithCoordinatorAsDefaultHolder() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen siti = new Dosen("1980061202", "Dr. Siti Rahmawati", null);
        when(mataKuliahRepository.findById("IF2110")).thenReturn(Optional.of(mk));
        when(dosenRepository.findByNomorIndukDosen("1975031501")).thenReturn(Optional.of(budi));
        when(dosenRepository.findByNomorIndukDosen("1980061202")).thenReturn(Optional.of(siti));
        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF2110", "26271")).thenReturn(Optional.empty());
        when(mataKuliahBukaRepository.save(any(MataKuliahBuka.class))).thenAnswer(inv -> {
            MataKuliahBuka mkb = inv.getArgument(0);
            mkb.setIdMatkulBuka(7);
            return mkb;
        });
        when(kelasRepository.save(any(Kelas.class))).thenAnswer(inv -> inv.getArgument(0));

        BukaMataKuliahAdminDTO hasil = jadwalService.bukaMataKuliah(new BukaMataKuliahRequestDTO(
            "26271", "if2110", "1975031501", Arrays.asList(null, "1980061202", "  ")
        ));

        assertTrue(hasil.mataKuliahBukaBaru());
        assertEquals(7, hasil.idMatkulBuka());
        assertEquals(List.of("A", "B", "C"), hasil.kelas().stream().map(KelasAdminDTO::kodeKelas).toList());
        assertEquals(
            Arrays.asList("1975031501", "1980061202", "1975031501"),
            hasil.kelas().stream().map(KelasAdminDTO::nomorIndukPenanggungJawab).toList()
        );
        verify(kelasRepository, times(3)).save(any(Kelas.class));
        verify(kelasRepository, never()).findKodeKelasByIdMatkulBuka(any());
    }

    @Test
    void bukaMataKuliahContinuesAfterExistingClassCodesAndUpdatesCoordinator() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen widodo = new Dosen("1978042002", "Ir. Widodo", null);
        MataKuliahBuka mkb = new MataKuliahBuka(5, mk, "26271", budi);
        when(mataKuliahRepository.findById("IF2110")).thenReturn(Optional.of(mk));
        when(dosenRepository.findByNomorIndukDosen("1978042002")).thenReturn(Optional.of(widodo));
        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF2110", "26271")).thenReturn(Optional.of(mkb));
        when(mataKuliahBukaRepository.save(any(MataKuliahBuka.class))).thenAnswer(inv -> inv.getArgument(0));
        when(kelasRepository.findKodeKelasByIdMatkulBuka(5)).thenReturn(List.of("A", "B"));
        when(kelasRepository.save(any(Kelas.class))).thenAnswer(inv -> inv.getArgument(0));

        BukaMataKuliahAdminDTO hasil = jadwalService.bukaMataKuliah(new BukaMataKuliahRequestDTO(
            "26271", "IF2110", "1978042002", List.of("1978042002", "1978042002")
        ));

        assertFalse(hasil.mataKuliahBukaBaru());
        assertEquals(List.of("C", "D"), hasil.kelas().stream().map(KelasAdminDTO::kodeKelas).toList());
        assertEquals("1978042002", hasil.nomorIndukKoordinator());
        assertEquals("1978042002", mkb.getKoordinator().getNomorIndukDosen());
    }

    @Test
    void bukaMataKuliahRejectsInvalidInputWithoutSavingAnything() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Struktur Data", (short) 4);
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        when(mataKuliahRepository.findById("IF2110")).thenReturn(Optional.of(mk));
        when(mataKuliahRepository.findById("IF9999")).thenReturn(Optional.empty());
        when(dosenRepository.findByNomorIndukDosen("1975031501")).thenReturn(Optional.of(budi));
        when(dosenRepository.findByNomorIndukDosen("9999999999")).thenReturn(Optional.empty());

        assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(null));
        assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(
            new BukaMataKuliahRequestDTO("26271", "IF2110", "1975031501", List.of())));
        assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(
            new BukaMataKuliahRequestDTO("26271", "IF2110", "1975031501", Arrays.asList(new String[27]))));
        assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(
            new BukaMataKuliahRequestDTO("2627", "IF2110", "1975031501", List.of("1975031501"))));
        AdminException matkulHilang = assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(
            new BukaMataKuliahRequestDTO("26271", "IF9999", "1975031501", List.of("1975031501"))));
        assertEquals(HttpStatus.NOT_FOUND, matkulHilang.getStatus());
        AdminException dosenHilang = assertThrows(AdminException.class, () -> jadwalService.bukaMataKuliah(
            new BukaMataKuliahRequestDTO("26271", "IF2110", "1975031501", Arrays.asList(null, "9999999999"))));
        assertEquals(HttpStatus.NOT_FOUND, dosenHilang.getStatus());

        verify(mataKuliahBukaRepository, never()).save(any(MataKuliahBuka.class));
        verify(kelasRepository, never()).save(any(Kelas.class));
    }

    @Test
    void kodeKelasBerikutnyaSkipsUsedLettersAndStopsAtZ() {
        assertEquals(List.of("B", "D", "E"), AdminJadwalService.kodeKelasBerikutnya(Set.of("A", "C"), 3));
        assertEquals(List.of("A"), AdminJadwalService.kodeKelasBerikutnya(Set.of("01", "X1"), 1));
        Set<String> semuaKecualiZ = new java.util.HashSet<>();
        for (char c = 'A'; c < 'Z'; c++) {
            semuaKecualiZ.add(String.valueOf(c));
        }
        assertEquals(List.of("Z"), AdminJadwalService.kodeKelasBerikutnya(semuaKecualiZ, 3));
    }

    @Test
    void jadwalKuliahAndUjianDetectOverlapsAndAllowSelfUpdateAndAdjacentSlots() {
        MataKuliah mk1 = new MataKuliah("IF2110", "Algoritma", (short) 4);
        MataKuliah mk2 = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen dosenWidodo = new Dosen("1978042002", "Ir. Widodo", null);
        MataKuliahBuka mkb1 = new MataKuliahBuka(1, mk1, "26271", dosenBudi);
        MataKuliahBuka mkb2 = new MataKuliahBuka(2, mk2, "26271", dosenWidodo);
        Kelas kelasA = new Kelas(101, mkb1, "A", dosenBudi);
        Kelas kelasB = new Kelas(102, mkb2, "B", dosenWidodo);

        Kuliah existingKuliah = new Kuliah(
            50, kelasA, dosenBudi, (short) 2,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012", "KULIAH"
        );

        when(kelasRepository.findByIdWithDetails(102)).thenReturn(Optional.of(kelasB));
        when(dosenRepository.findByNomorIndukDosen("1978042002")).thenReturn(Optional.of(dosenWidodo));
        when(dosenRepository.findByNomorIndukDosen("1975031501")).thenReturn(Optional.of(dosenBudi));
        when(kuliahRepository.findBySemesterAndHariWithDetails("26271", (short) 2)).thenReturn(List.of(existingKuliah));
        when(kuliahRepository.save(any(Kuliah.class))).thenAnswer(inv -> {
            Kuliah k = inv.getArgument(0);
            if (k.getIdKuliah() == null) {
                k.setIdKuliah(51);
            }
            return k;
        });

        AdminException roomConflict = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalKuliah(
                new JadwalKuliahRequestDTO(102, "1978042002", 2, "09:00", "11:00", "ruang 9012", "KULIAH")
            )
        );
        assertEquals(HttpStatus.CONFLICT, roomConflict.getStatus());

        AdminException lecturerConflict = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalKuliah(
                new JadwalKuliahRequestDTO(102, "1975031501", 2, "09:30", "11:30", "Ruang 9013", "KULIAH")
            )
        );
        assertEquals(HttpStatus.CONFLICT, lecturerConflict.getStatus());

        AdminException invalidTime = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalKuliah(
                new JadwalKuliahRequestDTO(102, "1978042002", 2, "10:00", "10:00", "Ruang 9012", "KULIAH")
            )
        );
        assertEquals(HttpStatus.BAD_REQUEST, invalidTime.getStatus());

        JadwalKuliahAdminDTO adjacentCreated = jadwalService.tambahJadwalKuliah(
            new JadwalKuliahRequestDTO(102, "1978042002", 2, "10:00", "12:00", "Ruang 9012", "KULIAH")
        );
        assertEquals("10:00", adjacentCreated.jamMulai());

        when(kelasRepository.findByIdWithDetails(101)).thenReturn(Optional.of(kelasA));
        when(kuliahRepository.findByIdWithDetails(50)).thenReturn(Optional.of(existingKuliah));
        JadwalKuliahAdminDTO selfUpdated = jadwalService.ubahJadwalKuliah(
            50,
            new JadwalKuliahRequestDTO(101, "1975031501", 2, "08:30", "10:30", "Ruang 9012", "PRAKTIKUM")
        );
        assertEquals("08:30", selfUpdated.jamMulai());
        assertEquals("PRAKTIKUM", selfUpdated.tipePertemuan());

        // Edit tidak boleh memindahkan sesi ke kelas lain (hapus lalu tambah baru).
        AdminException kelasDiganti = assertThrows(
            AdminException.class,
            () -> jadwalService.ubahJadwalKuliah(
                50,
                new JadwalKuliahRequestDTO(102, "1975031501", 2, "08:30", "10:30", "Ruang 9012", "PRAKTIKUM")
            )
        );
        assertEquals(HttpStatus.BAD_REQUEST, kelasDiganti.getStatus());
        assertEquals(Integer.valueOf(101), existingKuliah.getKelas().getIdKelas());

        Ujian existingUjian = new Ujian(
            7, mkb1, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012"
        );
        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF3130", "26271")).thenReturn(Optional.of(mkb2));
        when(ujianRepository.findByTanggalAndRuanganWithDetails(LocalDate.of(2026, 10, 19), "Ruang 9012"))
            .thenReturn(List.of(existingUjian));

        AdminException examConflict = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalUjian(
                new JadwalUjianRequestDTO(null, "26271", "IF3130", "UTS", "2026-10-19", "09:00", "11:00", "Ruang 9012")
            )
        );
        assertEquals(HttpStatus.CONFLICT, examConflict.getStatus());

        when(ujianRepository.findByIdWithDetails(7)).thenReturn(Optional.of(existingUjian));
        when(ujianRepository.save(any(Ujian.class))).thenAnswer(inv -> inv.getArgument(0));
        JadwalUjianAdminDTO updatedUjian = jadwalService.ubahJadwalUjian(
            7,
            new JadwalUjianRequestDTO(null, null, null, "UTS", "2026-10-19", "08:30", "10:30", "Ruang 9012")
        );
        assertEquals("08:30", updatedUjian.jamMulai());
    }

    @Test
    void matriksGroupsRoomsExamDatesAndSlotsForKuliahAndUts() {
        MataKuliah mk1 = new MataKuliah("IF2110", "Algoritma", (short) 4);
        MataKuliah mk2 = new MataKuliah("IF3130", "Jaringan Komputer", (short) 3);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        MataKuliahBuka mkb1 = new MataKuliahBuka(1, mk1, "26271", dosenBudi);
        MataKuliahBuka mkb2 = new MataKuliahBuka(2, mk2, "26271", dosenBudi);
        Kelas kelasA = new Kelas(101, mkb1, "A", dosenBudi);

        Kuliah kuliahSenin = new Kuliah(
            1, kelasA, dosenBudi, (short) 1,
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Ruang 9013", "KULIAH"
        );
        Kuliah kuliahSelasa = new Kuliah(
            2, kelasA, dosenBudi, (short) 2,
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Lab Komputer 1", "PRAKTIKUM"
        );
        Ujian uts1 = new Ujian(
            10, mkb1, "UTS", LocalDate.of(2026, 10, 21),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012"
        );
        Ujian uts2 = new Ujian(
            11, mkb2, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(10, 0), LocalTime.of(12, 0), "Ruang 9013"
        );
        Ujian uas1 = new Ujian(
            12, mkb1, "UAS", LocalDate.of(2026, 12, 10),
            LocalTime.of(13, 0), LocalTime.of(15, 0), "Lab Komputer 1"
        );

        when(semesterAkademikResolver.resolveActiveSemester()).thenReturn(Optional.of("26271"));
        when(kuliahRepository.findBySemesterWithDetails("26271")).thenReturn(List.of(kuliahSenin, kuliahSelasa));
        when(ujianRepository.findBySemesterWithDetails("26271")).thenReturn(List.of(uts1, uts2, uas1));

        JadwalMatriksAdminDTO matriksKuliah = jadwalService.matriks(null, "KULIAH", null, null);
        assertEquals("26271", matriksKuliah.semesterAkademik());
        assertEquals(1, matriksKuliah.hariAktif());
        assertNull(matriksKuliah.tanggalAktif());
        assertEquals(List.of("Lab Komputer 1", "Ruang 9012", "Ruang 9013"), matriksKuliah.daftarRuangan());
        assertEquals(1, matriksKuliah.daftarSlot().size());
        assertEquals("IF2110", matriksKuliah.daftarSlot().get(0).kodeMatkul());
        assertEquals("Dr. Budi Santoso", matriksKuliah.daftarSlot().get(0).namaPengajar());

        JadwalMatriksAdminDTO matriksUts = jadwalService.matriks("26271", "UTS", null, null);
        assertEquals("UTS", matriksUts.jenis());
        assertEquals(List.of("2026-10-19", "2026-10-21"), matriksUts.daftarTanggalUjian());
        assertEquals("2026-10-19", matriksUts.tanggalAktif());
        assertEquals(1, matriksUts.hariAktif());
        assertEquals(1, matriksUts.daftarSlot().size());
        assertEquals("IF3130", matriksUts.daftarSlot().get(0).kodeMatkul());
        assertEquals("UTS", matriksUts.daftarSlot().get(0).jenisUjian());
    }

    @Test
    void jadwalUjianAssignsUpdatesDeletesAndRejectsDuplicateOrUnknownProctors() {
        MataKuliah mk = new MataKuliah("IF2110", "Algoritma", (short) 4);
        Dosen p1 = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen p2 = new Dosen("1978042002", "Ir. Widodo", null);
        Dosen p3 = new Dosen("1982061003", "Dr. Rina Kusuma", null);
        MataKuliahBuka mkb = new MataKuliahBuka(1, mk, "26271", p1);

        when(mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails("IF2110", "26271")).thenReturn(Optional.of(mkb));
        when(ujianRepository.findByTanggalAndRuanganWithDetails(LocalDate.of(2026, 10, 20), "Ruang 9012"))
            .thenReturn(List.of());
        when(dosenRepository.findByNomorIndukDosen("1975031501")).thenReturn(Optional.of(p1));
        when(dosenRepository.findByNomorIndukDosen("1978042002")).thenReturn(Optional.of(p2));
        when(dosenRepository.findByNomorIndukDosen("1982061003")).thenReturn(Optional.of(p3));
        when(ujianRepository.save(any(Ujian.class))).thenAnswer(inv -> {
            Ujian u = inv.getArgument(0);
            if (u.getIdUjian() == null) {
                u.setIdUjian(30);
            }
            return u;
        });

        AdminException duplicateProctor = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalUjian(new JadwalUjianRequestDTO(
                null, "26271", "IF2110", "UTS", "2026-10-20", "08:00", "10:00", "Ruang 9012",
                "1975031501", "1975031501", null
            ))
        );
        assertEquals(HttpStatus.BAD_REQUEST, duplicateProctor.getStatus());
        verify(ujianRepository, never()).save(any());

        when(dosenRepository.findByNomorIndukDosen("9999999999")).thenReturn(Optional.empty());
        when(dosenRepository.findById("9999999999")).thenReturn(Optional.empty());
        AdminException unknownProctor = assertThrows(
            AdminException.class,
            () -> jadwalService.tambahJadwalUjian(new JadwalUjianRequestDTO(
                null, "26271", "IF2110", "UTS", "2026-10-20", "08:00", "10:00", "Ruang 9012",
                "9999999999", null, null
            ))
        );
        assertEquals(HttpStatus.NOT_FOUND, unknownProctor.getStatus());

        JadwalUjianAdminDTO created = jadwalService.tambahJadwalUjian(new JadwalUjianRequestDTO(
            null, "26271", "IF2110", "UTS", "2026-10-20", "08:00", "10:00", "Ruang 9012",
            "1975031501", "1978042002", "1982061003"
        ));
        assertEquals("1975031501", created.pengawas1Nidn());
        assertEquals("Dr. Budi Santoso", created.pengawas1Nama());
        assertEquals("1978042002", created.pengawas2Nidn());
        assertEquals("Ir. Widodo", created.pengawas2Nama());
        assertEquals("1982061003", created.pengawas3Nidn());
        assertEquals("Dr. Rina Kusuma", created.pengawas3Nama());
        assertEquals(3, created.daftarPengawas().size());
        verify(pengawasUjianRepository, times(3)).save(any(PengawasUjian.class));

        Ujian savedUjian = new Ujian(
            30, mkb, "UTS", LocalDate.of(2026, 10, 20),
            LocalTime.of(8, 0), LocalTime.of(10, 0), "Ruang 9012"
        );
        when(ujianRepository.findByIdWithDetails(30)).thenReturn(Optional.of(savedUjian));
        JadwalUjianAdminDTO updated = jadwalService.ubahJadwalUjian(30, new JadwalUjianRequestDTO(
            null, "26271", "IF2110", "UTS", "2026-10-20", "08:00", "10:00", "Ruang 9012",
            null, "1982061003", null
        ));
        verify(pengawasUjianRepository).deleteByUjian_IdUjian(30);
        verify(pengawasUjianRepository).flush();
        assertEquals("1982061003", updated.pengawas1Nidn());
        assertNull(updated.pengawas2Nidn());
        assertEquals(1, updated.daftarPengawas().size());

        when(ujianRepository.findById(30)).thenReturn(Optional.of(savedUjian));
        jadwalService.hapusJadwalUjian(30);
        verify(pengawasUjianRepository, times(2)).deleteByUjian_IdUjian(30);
        verify(ujianRepository).delete(savedUjian);
    }
}
