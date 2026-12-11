package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.mahasiswa.JadwalPresentasiTerdekatDTO;
import com.unpar.scheduler.dto.mahasiswa.MahasiswaContextDTO;
import com.unpar.scheduler.dto.mahasiswa.MahasiswaDashboardDTO;
import com.unpar.scheduler.dto.mahasiswa.MatkulDiambilDTO;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.model.entity.Presentasi;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Merangkum status input mata kuliah dan jadwal presentasi terdekat milik mahasiswa pada semester terbaru.
@Service
@Transactional(readOnly = true)
public class MahasiswaDashboardService {

    static final String STATUS_AKAN_DATANG = "Akan Datang";
    static final String STATUS_SELESAI = "Selesai";

    private static final Comparator<Presentasi> BERDASARKAN_WAKTU_MULAI = Comparator
        .comparing((Presentasi presentasi) -> LocalDateTime.of(presentasi.getTanggal(), presentasi.getJamMulai()))
        .thenComparing(Presentasi::getIdPresentasi, Comparator.nullsLast(Comparator.naturalOrder()));

    private final KelasRepository kelasRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final PresentasiRepository presentasiRepository;
    private final NamaDosenPengajarResolver namaDosenPengajarResolver;

    public MahasiswaDashboardService(
        KelasRepository kelasRepository,
        PesertaKelasRepository pesertaKelasRepository,
        PresentasiRepository presentasiRepository,
        NamaDosenPengajarResolver namaDosenPengajarResolver
    ) {
        this.kelasRepository = kelasRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.presentasiRepository = presentasiRepository;
        this.namaDosenPengajarResolver = namaDosenPengajarResolver;
    }

    public MahasiswaContextDTO getContext(Mahasiswa mahasiswa) {
        String npmBersih = mahasiswa.getNpm().trim();
        String semesterTerbaru = ambilSemesterTerbaru();
        String labelSemester = SemesterAkademikResolver.formatSemesterLabel(semesterTerbaru);
        return new MahasiswaContextDTO(mahasiswa.getNama(), npmBersih, labelSemester);
    }

    public MahasiswaDashboardDTO getDashboard(Mahasiswa mahasiswa, LocalDateTime sekarang) {
        String npmBersih = mahasiswa.getNpm().trim();
        String semesterTerbaru = ambilSemesterTerbaru();
        String labelSemester = SemesterAkademikResolver.formatSemesterLabel(semesterTerbaru);
        String semesterLabel = SemesterAkademikResolver.formatSemesterDropdownLabel(semesterTerbaru);
        if (semesterTerbaru == null) {
            return new MahasiswaDashboardDTO(
                mahasiswa.getNama(),
                npmBersih,
                labelSemester,
                null,
                semesterLabel,
                false,
                List.of(),
                null
            );
        }

        List<PesertaKelas> peserta = pesertaKelasRepository
            .findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semesterTerbaru);
        boolean sudahInputMatkul;
        if (peserta.isEmpty()) {
            sudahInputMatkul = false;
        } else {
            sudahInputMatkul = true;
        }

        if (!sudahInputMatkul) {
            return new MahasiswaDashboardDTO(
                mahasiswa.getNama(),
                npmBersih,
                labelSemester,
                semesterTerbaru,
                semesterLabel,
                false,
                List.of(),
                null
            );
        }

        List<Kelas> daftarKelas = new ArrayList<>();
        for (PesertaKelas item : peserta) {
            daftarKelas.add(item.getKelas());
        }
        daftarKelas.sort(Comparator.comparing(kelas -> kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul()));

        Map<Integer, String> dosenPerKelas = namaDosenPengajarResolver.resolve(daftarKelas);
        List<MatkulDiambilDTO> matkulDiambil = new ArrayList<>();
        for (Kelas kelas : daftarKelas) {
            MataKuliah matkul = kelas.getMataKuliahBuka().getMatakuliah();
            String namaDosen = dosenPerKelas.getOrDefault(
                kelas.getIdKelas(),
                NamaDosenPengajarResolver.TANPA_DOSEN
            );
            matkulDiambil.add(new MatkulDiambilDTO(
                kelas.getIdKelas(),
                matkul.getIdMatkul(),
                matkul.getNama(),
                kelas.getKodeKelas(),
                namaDosen
            ));
        }

        List<Presentasi> presentasiSemesterIni = presentasiRepository
            .findByMahasiswaNpmAndSemester(mahasiswa.getNpm(), semesterTerbaru);
        JadwalPresentasiTerdekatDTO jadwal = pilihJadwalTerdekat(presentasiSemesterIni, sekarang);
        return new MahasiswaDashboardDTO(
            mahasiswa.getNama(),
            npmBersih,
            labelSemester,
            semesterTerbaru,
            semesterLabel,
            true,
            matkulDiambil,
            jadwal
        );
    }

    private String ambilSemesterTerbaru() {
        Optional<String> hasilSemester = kelasRepository.findLatestSemesterOverall();
        if (hasilSemester.isEmpty()) {
            return null;
        }
        String nilaiSemester = hasilSemester.get();
        if (nilaiSemester == null) {
            return null;
        }
        String semesterTerbaru = nilaiSemester.trim();
        if (semesterTerbaru.isEmpty()) {
            return null;
        }
        return semesterTerbaru;
    }

    // Presentasi yang belum berakhir dan paling awal diutamakan; bila semuanya sudah lewat, tampilkan yang terakhir.
    private JadwalPresentasiTerdekatDTO pilihJadwalTerdekat(List<Presentasi> daftarPresentasi, LocalDateTime sekarang) {
        Presentasi akanDatangTerdekat = null;
        Presentasi selesaiTerakhir = null;

        for (Presentasi presentasi : daftarPresentasi) {
            LocalDateTime waktuSelesai = LocalDateTime.of(presentasi.getTanggal(), presentasi.getJamSelesai());
            if (!waktuSelesai.isBefore(sekarang)) {
                if (akanDatangTerdekat == null || BERDASARKAN_WAKTU_MULAI.compare(presentasi, akanDatangTerdekat) < 0) {
                    akanDatangTerdekat = presentasi;
                }
            } else {
                if (selesaiTerakhir == null || BERDASARKAN_WAKTU_MULAI.compare(presentasi, selesaiTerakhir) > 0) {
                    selesaiTerakhir = presentasi;
                }
            }
        }

        if (akanDatangTerdekat != null) {
            return toDto(akanDatangTerdekat, STATUS_AKAN_DATANG);
        }
        if (selesaiTerakhir != null) {
            return toDto(selesaiTerakhir, STATUS_SELESAI);
        }
        return null;
    }

    private JadwalPresentasiTerdekatDTO toDto(Presentasi presentasi, String status) {
        MataKuliah matkul = presentasi.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah();
        return new JadwalPresentasiTerdekatDTO(
            matkul.getIdMatkul(),
            matkul.getNama(),
            presentasi.getTanggal(),
            presentasi.getJamMulai(),
            presentasi.getJamSelesai(),
            presentasi.getRuangan(),
            presentasi.getKelompok().getNoKelompok(),
            status
        );
    }
}
