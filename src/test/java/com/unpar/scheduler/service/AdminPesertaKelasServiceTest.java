package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.KelasPesertaAdminDTO;
import com.unpar.scheduler.dto.admin.MahasiswaPilihanAdminDTO;
import com.unpar.scheduler.dto.admin.PesertaMahasiswaPageDTO;
import com.unpar.scheduler.dto.admin.ResetPilihanResultDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminPesertaKelasServiceTest {

    private static final String SEMESTER = "26271";

    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private PesertaKelasRepository pesertaKelasRepository;
    @Mock
    private MahasiswaRepository mahasiswaRepository;
    @Mock
    private AnggotaKelompokRepository anggotaKelompokRepository;
    @Mock
    private PresentasiRepository presentasiRepository;

    private AdminPesertaKelasService service;

    @BeforeEach
    void setUp() {
        service = new AdminPesertaKelasService(
            kelasRepository,
            pesertaKelasRepository,
            mahasiswaRepository,
            anggotaKelompokRepository,
            presentasiRepository
        );
    }

    private static Mahasiswa mahasiswa(String npm, String nama) {
        return new Mahasiswa(npm, nama, null);
    }

    private static Kelas kelas(int id, String idMatkul, String namaMatkul, int sks, String kode, Dosen pemegang) {
        MataKuliah matkul = new MataKuliah(idMatkul, namaMatkul, (short) sks);
        MataKuliahBuka buka = new MataKuliahBuka(1, matkul, SEMESTER, null);
        return new Kelas(id, buka, kode, pemegang);
    }

    private static Kelompok kelompok(int id, Kelas kelas, int nomor) {
        return new Kelompok(id, kelas, (short) nomor, (short) 5, null);
    }

    @Test
    void daftarPerKelasMenyertakanKelasTanpaPesertaDanUrutDariKodeMatkulLaluKelas() {
        Dosen budi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Kelas if3110A = kelas(11, "IF3110", "Basis Data", 4, "A", budi);
        Kelas if3110B = kelas(12, "IF3110", "Basis Data", 4, "B", null);
        Kelas if2110A = kelas(13, "IF2110", "Algoritma dan Struktur Data", 4, "A", null);
        Mahasiswa aditya = mahasiswa("6182401001", "Aditya Nugraha Putra");
        Mahasiswa bunga = mahasiswa("6182401002", "Bunga Citra Lestari");

        when(kelasRepository.findBySemester(SEMESTER)).thenReturn(List.of(if3110B, if3110A, if2110A));
        when(pesertaKelasRepository.findBySemesterWithDetails(SEMESTER)).thenReturn(List.of(
            new PesertaKelas(1, aditya, if3110A),
            new PesertaKelas(2, bunga, if3110A),
            new PesertaKelas(3, aditya, if3110B)
        ));

        List<KelasPesertaAdminDTO> hasil = service.daftarPerKelas(SEMESTER);

        assertEquals(3, hasil.size());
        assertEquals("IF2110", hasil.get(0).idMatkul());
        assertEquals(0, hasil.get(0).jumlahPeserta());
        assertTrue(hasil.get(0).peserta().isEmpty());

        assertEquals("IF3110", hasil.get(1).idMatkul());
        assertEquals("A", hasil.get(1).kodeKelas());
        assertEquals("Dr. Budi Santoso", hasil.get(1).namaPemegangKelas());
        assertEquals(2, hasil.get(1).jumlahPeserta());
        assertEquals("6182401001", hasil.get(1).peserta().get(0).npm());
        assertEquals("Bunga Citra Lestari", hasil.get(1).peserta().get(1).nama());

        assertEquals("B", hasil.get(2).kodeKelas());
        assertNull(hasil.get(2).namaPemegangKelas());
        assertEquals(1, hasil.get(2).jumlahPeserta());
    }

    @Test
    void daftarPerKelasMenolakSemesterKosongAtauFormatSalah() {
        AdminException kosong = assertThrows(AdminException.class, () -> service.daftarPerKelas(" "));
        assertEquals(HttpStatus.BAD_REQUEST, kosong.getStatus());

        AdminException salah = assertThrows(AdminException.class, () -> service.daftarPerKelas("2627"));
        assertEquals(HttpStatus.BAD_REQUEST, salah.getStatus());
    }

    @Test
    void daftarPerMahasiswaMenyusunPilihanKelompokDanStatusPresentasi() {
        Mahasiswa aditya = mahasiswa("6182401001", "Aditya Nugraha Putra");
        Mahasiswa bunga = mahasiswa("6182401002", "Bunga Citra Lestari");
        Kelas if3110A = kelas(11, "IF3110", "Basis Data", 4, "A", null);
        Kelas if3140A = kelas(14, "IF3140", "Sistem Operasi", 3, "A", null);
        Kelompok kelompokDua = kelompok(20, if3110A, 2);

        PageRequest paging = PageRequest.of(0, 10);
        when(mahasiswaRepository.cariUntukPeserta("%%", paging))
            .thenReturn(new PageImpl<>(List.of(aditya, bunga), paging, 2));
        when(pesertaKelasRepository.findByNpmInAndSemesterWithDetails(List.of("6182401001", "6182401002"), SEMESTER))
            .thenReturn(List.of(
                new PesertaKelas(1, aditya, if3140A),
                new PesertaKelas(2, aditya, if3110A)
            ));
        when(anggotaKelompokRepository.findByMahasiswaNpmInAndSemesterWithDetails(
            List.of("6182401001", "6182401002"), SEMESTER))
            .thenReturn(List.of(new AnggotaKelompok(5, aditya, kelompokDua, if3110A)));
        when(presentasiRepository.findKelompokIdsYangTerjadwal(List.of(20))).thenReturn(List.of(20));
        when(mahasiswaRepository.count()).thenReturn(2L);
        when(pesertaKelasRepository.countMahasiswaBySemester(SEMESTER)).thenReturn(1L);

        PesertaMahasiswaPageDTO hasil = service.daftarPerMahasiswa(SEMESTER, null, null, 1, 10);

        assertEquals(2L, hasil.totalMahasiswa());
        assertEquals(1L, hasil.sudahMengisi());
        assertEquals(2L, hasil.totalBaris());
        assertEquals(1, hasil.totalHalaman());
        assertEquals(2, hasil.baris().size());

        MahasiswaPilihanAdminDTO barisAditya = hasil.baris().get(0);
        assertEquals("6182401001", barisAditya.npm());
        assertTrue(barisAditya.sudahMengisi());
        assertEquals(2, barisAditya.jumlahKelas());
        assertEquals(7, barisAditya.jumlahSks());
        assertEquals(1, barisAditya.jumlahKelompok());
        assertTrue(barisAditya.adaPresentasiTerjadwal());
        // diurutkan menurut kode mata kuliah: IF3110 lebih dulu dari IF3140
        assertEquals("IF3110", barisAditya.pilihan().get(0).idMatkul());
        assertEquals(Integer.valueOf(2), barisAditya.pilihan().get(0).noKelompok());
        assertTrue(barisAditya.pilihan().get(0).presentasiTerjadwal());
        assertEquals("IF3140", barisAditya.pilihan().get(1).idMatkul());
        assertNull(barisAditya.pilihan().get(1).noKelompok());
        assertFalse(barisAditya.pilihan().get(1).presentasiTerjadwal());

        MahasiswaPilihanAdminDTO barisBunga = hasil.baris().get(1);
        assertFalse(barisBunga.sudahMengisi());
        assertEquals(0, barisBunga.jumlahKelas());
        assertTrue(barisBunga.pilihan().isEmpty());
    }

    @Test
    void daftarPerMahasiswaMemilihQueryMenurutStatusDanMembersihkanKataKunci() {
        PageRequest paging = PageRequest.of(1, 5);
        when(mahasiswaRepository.cariSudahMengisiKelas("%budi%", SEMESTER, paging))
            .thenReturn(new PageImpl<>(List.of(), paging, 0));
        when(mahasiswaRepository.cariBelumMengisiKelas("%618%", SEMESTER, PageRequest.of(0, 10)))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        when(mahasiswaRepository.count()).thenReturn(0L);
        when(pesertaKelasRepository.countMahasiswaBySemester(SEMESTER)).thenReturn(0L);

        PesertaMahasiswaPageDTO sudah = service.daftarPerMahasiswa(SEMESTER, "  Budi%_ ", "SUDAH", 2, 5);
        assertEquals(2, sudah.halaman());
        assertEquals(5, sudah.ukuran());
        assertTrue(sudah.baris().isEmpty());
        assertEquals(1, sudah.totalHalaman());

        PesertaMahasiswaPageDTO belum = service.daftarPerMahasiswa(SEMESTER, "618", "belum", 0, 0);
        assertEquals(1, belum.halaman());
        assertEquals(10, belum.ukuran());
    }

    @Test
    void daftarPerMahasiswaMenolakStatusAsing() {
        AdminException error = assertThrows(AdminException.class,
            () -> service.daftarPerMahasiswa(SEMESTER, null, "mungkin", 1, 10));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
    }

    @Test
    void resetMenghapusSemuaPilihanSemesterTanpaMenyentuhKelompokBilaTidakAda() {
        Mahasiswa aditya = mahasiswa("6182401001", "Aditya Nugraha Putra");
        List<PesertaKelas> pilihan = List.of(
            new PesertaKelas(1, aditya, kelas(11, "IF3110", "Basis Data", 4, "A", null)),
            new PesertaKelas(2, aditya, kelas(14, "IF3140", "Sistem Operasi", 3, "A", null))
        );
        when(mahasiswaRepository.findByNpmForUpdate("6182401001")).thenReturn(Optional.of(aditya));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails("6182401001", SEMESTER)).thenReturn(pilihan);
        when(anggotaKelompokRepository.findByMahasiswaNpmInAndSemesterWithDetails(List.of("6182401001"), SEMESTER))
            .thenReturn(List.of());

        ResetPilihanResultDTO hasil = service.reset("6182401001", SEMESTER, false);

        assertEquals("6182401001", hasil.npm());
        assertEquals(SEMESTER, hasil.semesterAkademik());
        assertEquals(2, hasil.jumlahKelasDihapus());
        assertEquals(0, hasil.jumlahKelompokDikeluarkan());
        verify(pesertaKelasRepository).deleteAll(pilihan);
        verify(anggotaKelompokRepository, never()).deleteAll(anyList());
    }

    @Test
    void resetDenganKelompokButuhKonfirmasiLaluMengeluarkanKeanggotaanSebelumMenghapusPilihan() {
        Mahasiswa aditya = mahasiswa("6182401001", "Aditya Nugraha Putra");
        Kelas if3110A = kelas(11, "IF3110", "Basis Data", 4, "A", null);
        List<PesertaKelas> pilihan = List.of(new PesertaKelas(1, aditya, if3110A));
        List<AnggotaKelompok> keanggotaan =
            List.of(new AnggotaKelompok(5, aditya, kelompok(20, if3110A, 2), if3110A));
        when(mahasiswaRepository.findByNpmForUpdate("6182401001")).thenReturn(Optional.of(aditya));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails("6182401001", SEMESTER)).thenReturn(pilihan);
        when(anggotaKelompokRepository.findByMahasiswaNpmInAndSemesterWithDetails(List.of("6182401001"), SEMESTER))
            .thenReturn(keanggotaan);
        when(presentasiRepository.findKelompokIdsYangTerjadwal(List.of(20))).thenReturn(List.of());

        AdminException belumKonfirmasi = assertThrows(AdminException.class,
            () -> service.reset("6182401001", SEMESTER, false));
        assertEquals(HttpStatus.CONFLICT, belumKonfirmasi.getStatus());
        assertTrue(belumKonfirmasi.getMessage().contains("kelompok tugas besar"));
        assertTrue(belumKonfirmasi.getMessage().contains("IF3110 Basis Data kelas A kelompok 2"));
        verify(pesertaKelasRepository, never()).deleteAll(anyList());
        verify(anggotaKelompokRepository, never()).deleteAll(anyList());

        ResetPilihanResultDTO hasil = service.reset("6182401001", SEMESTER, true);
        assertEquals(1, hasil.jumlahKelasDihapus());
        assertEquals(1, hasil.jumlahKelompokDikeluarkan());
        InOrder urutan = inOrder(anggotaKelompokRepository, pesertaKelasRepository);
        urutan.verify(anggotaKelompokRepository).deleteAll(keanggotaan);
        urutan.verify(anggotaKelompokRepository).flush();
        urutan.verify(pesertaKelasRepository).deleteAll(pilihan);
    }

    @Test
    void resetDitolakBilaKelompokSudahPunyaJadwalPresentasiWalauSudahDikonfirmasi() {
        Mahasiswa aditya = mahasiswa("6182401001", "Aditya Nugraha Putra");
        Kelas if3110A = kelas(11, "IF3110", "Basis Data", 4, "A", null);
        List<PesertaKelas> pilihan = List.of(new PesertaKelas(1, aditya, if3110A));
        when(mahasiswaRepository.findByNpmForUpdate("6182401001")).thenReturn(Optional.of(aditya));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails("6182401001", SEMESTER)).thenReturn(pilihan);
        when(anggotaKelompokRepository.findByMahasiswaNpmInAndSemesterWithDetails(List.of("6182401001"), SEMESTER))
            .thenReturn(List.of(new AnggotaKelompok(5, aditya, kelompok(20, if3110A, 2), if3110A)));
        when(presentasiRepository.findKelompokIdsYangTerjadwal(List.of(20))).thenReturn(List.of(20));

        AdminException error = assertThrows(AdminException.class,
            () -> service.reset("6182401001", SEMESTER, true));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertTrue(error.getMessage().contains("jadwal presentasi"));
        verify(pesertaKelasRepository, never()).deleteAll(anyList());
        verify(anggotaKelompokRepository, never()).deleteAll(anyList());
    }

    @Test
    void resetMenolakMahasiswaTidakDikenalDanMahasiswaYangBelumMengisi() {
        when(mahasiswaRepository.findByNpmForUpdate("9999999999")).thenReturn(Optional.empty());
        AdminException tidakAda = assertThrows(AdminException.class,
            () -> service.reset("9999999999", SEMESTER, false));
        assertEquals(HttpStatus.NOT_FOUND, tidakAda.getStatus());

        Mahasiswa bunga = mahasiswa("6182401002", "Bunga Citra Lestari");
        when(mahasiswaRepository.findByNpmForUpdate("6182401002")).thenReturn(Optional.of(bunga));
        when(pesertaKelasRepository.findByNpmAndSemesterWithDetails("6182401002", SEMESTER)).thenReturn(List.of());
        AdminException kosong = assertThrows(AdminException.class,
            () -> service.reset("6182401002", SEMESTER, false));
        assertEquals(HttpStatus.CONFLICT, kosong.getStatus());
        assertTrue(kosong.getMessage().contains("belum memiliki pilihan"));
        verify(pesertaKelasRepository, never()).deleteAll(anyList());
    }

    @Test
    void resetMemvalidasiNpmDanSemesterSebelumMengaksesDatabase() {
        AdminException npmKosong = assertThrows(AdminException.class, () -> service.reset(" ", SEMESTER, false));
        assertEquals(HttpStatus.BAD_REQUEST, npmKosong.getStatus());
        AdminException semesterSalah = assertThrows(AdminException.class,
            () -> service.reset("6182401001", "abc", false));
        assertEquals(HttpStatus.BAD_REQUEST, semesterSalah.getStatus());
    }
}
