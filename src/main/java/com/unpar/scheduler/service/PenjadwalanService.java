package com.unpar.scheduler.service;

import com.unpar.scheduler.config.AuthenticatedUserHelper;
import com.unpar.scheduler.dto.dashboard.DosenDashboardSummaryDTO;
import com.unpar.scheduler.dto.dashboard.MataKuliahAjarItemDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
import com.unpar.scheduler.dto.kelompok.AnggotaItemDTO;
import com.unpar.scheduler.dto.penjadwalan.AnggotaPenjadwalanDTO;
import com.unpar.scheduler.dto.penjadwalan.BarisMatriksMingguanDTO;
import com.unpar.scheduler.dto.penjadwalan.CekBentrokRequestDTO;
import com.unpar.scheduler.dto.penjadwalan.CekBentrokResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.HariMingguanDTO;
import com.unpar.scheduler.dto.penjadwalan.KelasPenjadwalanDTO;
import com.unpar.scheduler.dto.penjadwalan.KelompokPenjadwalanDTO;
import com.unpar.scheduler.dto.penjadwalan.KonflikDetailDTO;
import com.unpar.scheduler.dto.penjadwalan.MatriksMingguanResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.MatriksPenjadwalanResponseDTO;
import com.unpar.scheduler.dto.penjadwalan.PresentasiTerjadwalDTO;
import com.unpar.scheduler.dto.penjadwalan.RuanganOptionDTO;
import com.unpar.scheduler.dto.penjadwalan.SelMatriksMingguanDTO;
import com.unpar.scheduler.dto.penjadwalan.SemesterPenjadwalanContextDTO;
import com.unpar.scheduler.dto.penjadwalan.SimpanPresentasiRequestDTO;
import com.unpar.scheduler.dto.penjadwalan.SlotMatriksDTO;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional
public class PenjadwalanService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DOT_TIME_FMT = DateTimeFormatter.ofPattern("HH.mm");

    // Rentang matriks penjadwalan: Senin - Jumat, mulai pukul 07:00.
    private static final int GRID_JUMLAH_HARI = 5;
    private static final int GRID_JAM_MULAI = 7;
    private static final int GRID_JUMLAH_JAM_MINGGUAN = 11;
    private static final int GRID_JAM_AKHIR_HARIAN = 17;
    private static final int DURASI_DEFAULT_MENIT = 30;
    private static final int KAPASITAS_DEFAULT = 4;
    private static final int LANGKAH_MAKSIMAL_MENIT = 30;

    private final DosenDashboardService dosenDashboardService;
    private final KelasRepository kelasRepository;
    private final KelompokRepository kelompokRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final PresentasiRepository presentasiRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;

    public PenjadwalanService(
        DosenDashboardService dosenDashboardService,
        KelasRepository kelasRepository,
        KelompokRepository kelompokRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        PesertaKelasRepository pesertaKelasRepository,
        KuliahRepository kuliahRepository,
        UjianRepository ujianRepository,
        PengawasUjianRepository pengawasUjianRepository,
        PresentasiRepository presentasiRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository
    ) {
        this.dosenDashboardService = dosenDashboardService;
        this.kelasRepository = kelasRepository;
        this.kelompokRepository = kelompokRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.presentasiRepository = presentasiRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
    }

    /**
     * Predikat irisan waktu 4 dimensi: mulaiA < selesaiB && mulaiB < selesaiA
     */
    public static boolean isOverlapping(LocalTime mulaiA, LocalTime selesaiA, LocalTime mulaiB, LocalTime selesaiB) {
        if (mulaiA == null || selesaiA == null || mulaiB == null || selesaiB == null) {
            return false;
        }
        return mulaiA.isBefore(selesaiB) && mulaiB.isBefore(selesaiA);
    }

    @Transactional(readOnly = true)
    public SemesterPenjadwalanContextDTO getSemesterContext(String requestedSemester) {
        List<SemesterOptionDTO> daftarSemester = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        String terbaru = semesterTerbaru(daftarSemester);

        String aktif = terbaru;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            aktif = requestedSemester.trim();
        }

        boolean isTerbaru = terbaru == null || terbaru.equals(aktif);
        return new SemesterPenjadwalanContextDTO(
            aktif,
            SemesterAkademikResolver.formatSemesterDropdownLabel(aktif),
            terbaru,
            isTerbaru,
            !isTerbaru,
            daftarSemester
        );
    }

    private String semesterTerbaru(List<SemesterOptionDTO> daftarSemester) {
        if (!daftarSemester.isEmpty()) {
            return daftarSemester.get(0).kode();
        }
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(semester -> !semester.isEmpty())
            .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<KelasPenjadwalanDTO> getDaftarKelasDosen(String dosenId) {
        return getDaftarKelasDosen(dosenId, null);
    }

    @Transactional(readOnly = true)
    public List<KelasPenjadwalanDTO> getDaftarKelasDosen(String dosenId, String semester) {
        DosenDashboardSummaryDTO summary;
        if (semester == null || semester.isBlank()) {
            summary = dosenDashboardService.getDashboardSummary(dosenId);
        } else {
            summary = dosenDashboardService.getDashboardSummary(dosenId, semester.trim());
        }
        if (summary.mataKuliahAjar() == null) {
            return new ArrayList<>();
        }

        Map<Integer, KelasPenjadwalanDTO> kelasUnik = new LinkedHashMap<>();
        for (MataKuliahAjarItemDTO mataKuliahAjar : summary.mataKuliahAjar()) {
            if (mataKuliahAjar.idKelas() == null) {
                continue;
            }
            String ruangan = ruanganBermakna(mataKuliahAjar.ruangan());
            KelasPenjadwalanDTO sudahAda = kelasUnik.get(mataKuliahAjar.idKelas());
            // Ruangan diambil dari jadwal kuliah pertama yang punya ruangan; null bila belum ada jadwal kuliah.
            if (sudahAda == null || (sudahAda.ruanganDefault() == null && ruangan != null)) {
                kelasUnik.put(mataKuliahAjar.idKelas(), new KelasPenjadwalanDTO(
                    mataKuliahAjar.idKelas(),
                    mataKuliahAjar.idMatkul(),
                    mataKuliahAjar.namaMatkul(),
                    mataKuliahAjar.kodeKelas(),
                    mataKuliahAjar.sks(),
                    ruangan,
                    summary.namaDosen(),
                    summary.email()
                ));
            }
        }
        return new ArrayList<>(kelasUnik.values());
    }

    /** Ruangan yang benar-benar terisi; null bila kosong atau hanya "-". */
    private static String ruanganBermakna(String ruangan) {
        if (ruangan == null || ruangan.isBlank() || "-".equals(ruangan.trim())) {
            return null;
        }
        return ruangan.trim();
    }

    /** Daftar ruangan berasal dari ruangan yang sudah dipakai pada jadwal kuliah, ujian, dan presentasi. */
    @Transactional(readOnly = true)
    public List<RuanganOptionDTO> getDaftarRuangan() {
        Map<String, RuanganOptionDTO> ruanganUnik = new LinkedHashMap<>();
        for (String ruangan : kuliahRepository.findDistinctRuangan()) {
            addRuangan(ruanganUnik, ruangan);
        }
        for (String ruangan : ujianRepository.findDistinctRuangan()) {
            addRuangan(ruanganUnik, ruangan);
        }
        for (String ruangan : presentasiRepository.findDistinctRuangan()) {
            addRuangan(ruanganUnik, ruangan);
        }

        List<RuanganOptionDTO> hasil = new ArrayList<>(ruanganUnik.values());
        hasil.sort(Comparator.comparing(RuanganOptionDTO::kodeRuangan, String.CASE_INSENSITIVE_ORDER));
        return hasil;
    }

    private void addRuangan(Map<String, RuanganOptionDTO> map, String rawRoom) {
        String ruangan = ruanganBermakna(rawRoom);
        if (ruangan == null) {
            return;
        }
        map.putIfAbsent(ruangan.toLowerCase(), new RuanganOptionDTO(ruangan, ruangan, null));
    }

    @Transactional(readOnly = true)
    public List<KelompokPenjadwalanDTO> getKelompokByKelas(Integer idKelas) {
        if (idKelas == null) {
            return Collections.emptyList();
        }

        List<Kelompok> daftarKelompok = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        if (daftarKelompok.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Integer, List<AnggotaItemDTO>> anggotaPerKelompok = anggotaItemPerKelompok(
            anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas)
        );
        Map<Integer, Presentasi> presentasiPerKelompok = presentasiPerKelompok(
            presentasiRepository.findByKelasIdWithDetails(idKelas)
        );

        List<KelompokPenjadwalanDTO> hasil = new ArrayList<>();
        for (Kelompok kelompok : daftarKelompok) {
            List<AnggotaPenjadwalanDTO> anggota = toAnggotaPenjadwalanList(
                anggotaPerKelompok.getOrDefault(kelompok.getIdKelompok(), Collections.emptyList())
            );
            Presentasi presentasi = presentasiPerKelompok.get(kelompok.getIdKelompok());
            if (presentasi == null) {
                hasil.add(toKelompokBelumTerjadwal(kelompok, anggota));
            } else {
                hasil.add(toKelompokTerjadwal(kelompok, presentasi, anggota));
            }
        }
        return hasil;
    }

    private static Map<Integer, List<AnggotaItemDTO>> anggotaItemPerKelompok(List<AnggotaKelompok> daftarAnggota) {
        Map<Integer, List<AnggotaItemDTO>> hasil = new HashMap<>();
        for (AnggotaKelompok anggota : daftarAnggota) {
            if (anggota.getKelompok() == null || anggota.getMahasiswa() == null) {
                continue;
            }
            hasil.computeIfAbsent(anggota.getKelompok().getIdKelompok(), id -> new ArrayList<>())
                .add(new AnggotaItemDTO(anggota.getMahasiswa().getNpm(), anggota.getMahasiswa().getNama()));
        }
        return hasil;
    }

    private static Map<Integer, Presentasi> presentasiPerKelompok(List<Presentasi> daftarPresentasi) {
        Map<Integer, Presentasi> hasil = new HashMap<>();
        for (Presentasi presentasi : daftarPresentasi) {
            if (presentasi.getKelompok() != null) {
                hasil.put(presentasi.getKelompok().getIdKelompok(), presentasi);
            }
        }
        return hasil;
    }

    private KelompokPenjadwalanDTO toKelompokTerjadwal(
        Kelompok kelompok,
        Presentasi presentasi,
        List<AnggotaPenjadwalanDTO> anggota
    ) {
        int nomor = nomorKelompok(kelompok);
        int durasi;
        if (punyaDurasi(kelompok)) {
            durasi = kelompok.getDurasiPresentasi();
        } else {
            durasi = computeDurationMinutes(presentasi.getJamMulai(), presentasi.getJamSelesai(), DURASI_DEFAULT_MENIT);
        }
        return new KelompokPenjadwalanDTO(
            kelompok.getIdKelompok(),
            nomor,
            nomor,
            normalizeTopik(kelompok.getTopik(), nomor),
            kapasitas(kelompok),
            durasi,
            true,
            presentasi.getIdPresentasi(),
            KalenderPekanHelper.namaHari(presentasi.getTanggal().getDayOfWeek().getValue()),
            presentasi.getTanggal().toString(),
            presentasi.getJamMulai().format(TIME_FMT),
            presentasi.getJamSelesai().format(TIME_FMT),
            presentasi.getRuangan(),
            presentasi.getCatatan(),
            anggota
        );
    }

    private KelompokPenjadwalanDTO toKelompokBelumTerjadwal(Kelompok kelompok, List<AnggotaPenjadwalanDTO> anggota) {
        int nomor = nomorKelompok(kelompok);
        return new KelompokPenjadwalanDTO(
            kelompok.getIdKelompok(),
            nomor,
            nomor,
            normalizeTopik(kelompok.getTopik(), nomor),
            kapasitas(kelompok),
            resolveKelompokDurasi(kelompok),
            false,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            anggota
        );
    }

    private String normalizeTopik(String rawTopik, int nomorKelompok) {
        if (rawTopik == null || rawTopik.isBlank()) {
            return "Belum ada topik tugas besar";
        }
        String trimmed = rawTopik.trim();
        if ("-".equals(trimmed)
            || "belum ditentukan".equalsIgnoreCase(trimmed)
            || ("Kelompok " + nomorKelompok).equalsIgnoreCase(trimmed)
            || trimmed.matches("(?i)^Kelompok\\s+\\d+$")) {
            return "Belum ada topik tugas besar";
        }
        return trimmed;
    }

    private List<AnggotaPenjadwalanDTO> toAnggotaPenjadwalanList(List<AnggotaItemDTO> daftarAnggota) {
        if (daftarAnggota == null || daftarAnggota.isEmpty()) {
            return Collections.emptyList();
        }
        List<AnggotaPenjadwalanDTO> hasil = new ArrayList<>(daftarAnggota.size());
        for (int i = 0; i < daftarAnggota.size(); i++) {
            AnggotaItemDTO anggota = daftarAnggota.get(i);
            hasil.add(new AnggotaPenjadwalanDTO(anggota.npm(), anggota.nama(), i == 0));
        }
        return hasil;
    }

    /**
     * Matriks jadwal gabungan 5 hari (Senin - Jumat, 07:00 - 18:00) berbasis tanggal kalender.
     * Pekan perkuliahan vs pekan ujian (UTS/UAS multi-minggu) terdeteksi otomatis dari tabel ujian.
     */
    @Transactional(readOnly = true)
    public MatriksMingguanResponseDTO getMatriksMingguan(
        Integer idKelas,
        Integer idKelompok,
        LocalDate tanggalMulai,
        String dosenId
    ) {
        return getMatriksMingguan(idKelas, idKelompok, tanggalMulai, dosenId, null);
    }

    private record PekanMatriks(
        LocalDate seninDefault,
        LocalDate senin,
        LocalDate jumat,
        KalenderPekanHelper.InfoPekan infoPekan,
        List<HariMingguanDTO> daftarHari
    ) {
    }

    @Transactional(readOnly = true)
    public MatriksMingguanResponseDTO getMatriksMingguan(
        Integer idKelas,
        Integer idKelompok,
        LocalDate tanggalMulai,
        String dosenId,
        Integer requestedDurasiMenit
    ) {
        if (idKelas == null) {
            throw DosenException.badRequest("Kelas wajib dipilih.");
        }
        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> DosenException.notFound("Kelas tidak ditemukan."));

        String semester = resolveSemesterKelas(kelas);
        boolean isSemesterTerbaru = isLatestSemester(semester);
        KalenderPekanHelper.RentangUjianSemester rentangUjian = rentangUjianSemester(semester);
        PekanMatriks pekan = hitungPekanMatriks(semester, isSemesterTerbaru, rentangUjian, tanggalMulai);

        Kelompok kelompokTerpilih = pilihKelompok(
            kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas), idKelompok
        );
        // Kelas tanpa kelompok: tidak ada kelompok aktif (null / 0), matriks tetap menampilkan jadwal dosen dan mahasiswa.
        Integer activeKelompokId = idKelompokAktif(kelompokTerpilih);
        int activeNoKelompok = nomorKelompokAktif(kelompokTerpilih);

        WeeklyBatchContext weeklyCtx = loadWeeklyBatchContext(
            idKelas, kelas, semester, activeKelompokId, pekan.senin(), pekan.jumat(), dosenId,
            pekan.infoPekan().isPekanUjian()
        );
        int durasiMenit = tentukanDurasiMingguan(
            requestedDurasiMenit, kelompokTerpilih, weeklyCtx.presentasiByKelompokId().get(activeKelompokId)
        );
        return bangunResponsMatriksMingguan(
            idKelas, kelas, semester, isSemesterTerbaru, rentangUjian, pekan,
            activeKelompokId, activeNoKelompok, durasiMenit, weeklyCtx
        );
    }

    private PekanMatriks hitungPekanMatriks(
        String semester,
        boolean isSemesterTerbaru,
        KalenderPekanHelper.RentangUjianSemester rentangUjian,
        LocalDate tanggalMulai
    ) {
        LocalDate seninDefault = KalenderPekanHelper.tentukanSeninPekan(
            null, isSemesterTerbaru, tanggalEventTerawal(semester, isSemesterTerbaru, rentangUjian), LocalDate.now()
        );
        LocalDate senin = seninDefault;
        if (tanggalMulai != null) {
            senin = KalenderPekanHelper.toMonday(tanggalMulai);
        }
        LocalDate jumat = senin.plusDays(GRID_JUMLAH_HARI - 1);
        return new PekanMatriks(
            seninDefault,
            senin,
            jumat,
            rentangUjian.klasifikasiPekan(senin),
            KalenderPekanHelper.buatDaftarHari(senin)
        );
    }

    private MatriksMingguanResponseDTO bangunResponsMatriksMingguan(
        Integer idKelas,
        Kelas kelas,
        String semester,
        boolean isSemesterTerbaru,
        KalenderPekanHelper.RentangUjianSemester rentangUjian,
        PekanMatriks pekan,
        Integer activeKelompokId,
        int activeNoKelompok,
        int durasiMenit,
        WeeklyBatchContext weeklyCtx
    ) {
        MataKuliah mataKuliah = kelas.getMataKuliahBuka().getMatakuliah();
        String idMatkul = mataKuliah.getIdMatkul();
        String namaMatkul = resolveCourseName(mataKuliah);
        String namaKelasFull = idMatkul + " - " + namaMatkul + " (Kelas " + kelas.getKodeKelas() + ")";

        RawCell[][] grid = isiGridMingguan(
            weeklyCtx, idKelas, kelas, activeKelompokId, durasiMenit, namaMatkul,
            pekan.infoPekan().isPekanUjian(), pekan.daftarHari()
        );
        return new MatriksMingguanResponseDTO(
            idKelas,
            namaKelasFull,
            idMatkul,
            namaMatkul,
            resolveDefaultRuanganKelas(weeklyCtx.kuliahKelasIni()),
            activeKelompokId,
            activeNoKelompok,
            durasiMenit,
            semester,
            SemesterAkademikResolver.formatSemesterDropdownLabel(semester),
            isSemesterTerbaru,
            !isSemesterTerbaru,
            pekan.infoPekan().jenisPekan(),
            pekan.infoPekan().labelPekan(),
            rentangUjian.nearestPerkuliahanMonday(pekan.seninDefault()).toString(),
            rentangUjian.utsStartDateStr(),
            rentangUjian.uasStartDateStr(),
            pekan.senin().toString(),
            pekan.jumat().toString(),
            KalenderPekanHelper.formatRentangLabel(pekan.senin(), pekan.jumat()),
            pekan.senin().minusWeeks(1).toString(),
            pekan.senin().plusWeeks(1).toString(),
            pekan.daftarHari(),
            buildMergedRowsWithRowSpan(grid, pekan.daftarHari())
        );
    }

    private static Integer idKelompokAktif(Kelompok kelompok) {
        if (kelompok == null) {
            return null;
        }
        return kelompok.getIdKelompok();
    }

    private static int nomorKelompokAktif(Kelompok kelompok) {
        if (kelompok == null || kelompok.getNoKelompok() == null) {
            return 0;
        }
        return kelompok.getNoKelompok();
    }

    private KalenderPekanHelper.RentangUjianSemester rentangUjianSemester(String semester) {
        if (semester.isEmpty()) {
            return KalenderPekanHelper.RentangUjianSemester.KOSONG;
        }
        return KalenderPekanHelper.bangunRentangUjian(ujianRepository.findRentangTanggalUjianBySemester(semester));
    }

    private LocalDate tanggalEventTerawal(
        String semester,
        boolean isSemesterTerbaru,
        KalenderPekanHelper.RentangUjianSemester rentangUjian
    ) {
        if (isSemesterTerbaru || semester.isEmpty()) {
            return null;
        }
        return KalenderPekanHelper.earliestDate(
            rentangUjian.tanggalUjianTerawal().orElse(null),
            presentasiRepository.findEarliestTanggalBySemester(semester)
        );
    }

    private Kelompok pilihKelompok(List<Kelompok> daftarKelompok, Integer idKelompok) {
        if (daftarKelompok.isEmpty()) {
            return null;
        }
        Kelompok ditemukan = findKelompokById(daftarKelompok, idKelompok);
        if (ditemukan == null) {
            return daftarKelompok.get(0);
        }
        return ditemukan;
    }

    private int tentukanDurasiMingguan(Integer requestedDurasiMenit, Kelompok kelompok, Presentasi presentasiKelompok) {
        if (requestedDurasiMenit != null && requestedDurasiMenit > 0) {
            return requestedDurasiMenit;
        }
        if (punyaDurasi(kelompok)) {
            return kelompok.getDurasiPresentasi();
        }
        if (presentasiKelompok != null) {
            return computeDurationMinutes(
                presentasiKelompok.getJamMulai(), presentasiKelompok.getJamSelesai(), DURASI_DEFAULT_MENIT
            );
        }
        return DURASI_DEFAULT_MENIT;
    }

    private RawCell[][] isiGridMingguan(
        WeeklyBatchContext ctx,
        Integer idKelas,
        Kelas kelas,
        Integer idKelompok,
        int durasiMenit,
        String namaMatkul,
        boolean isPekanUjian,
        List<HariMingguanDTO> hariList
    ) {
        RawCell[][] grid = new RawCell[GRID_JUMLAH_JAM_MINGGUAN][GRID_JUMLAH_HARI];
        for (int indexHari = 0; indexHari < GRID_JUMLAH_HARI; indexHari++) {
            HariMingguanDTO hari = hariList.get(indexHari);
            KonteksSel konteks = new KonteksSel(
                ctx,
                idKelas,
                idMatkulBuka(kelas),
                idKelompok,
                isPekanUjian,
                nomorHari(hari.hariKe()),
                LocalDate.parse(hari.tanggal())
            );

            for (int indexJam = 0; indexJam < GRID_JUMLAH_JAM_MINGGUAN; indexJam++) {
                int jam = GRID_JAM_MULAI + indexJam;
                grid[indexJam][indexHari] = evaluateWeeklyCellState(
                    konteks, kelas, durasiMenit, namaMatkul, LocalTime.of(jam, 0), LocalTime.of(jam + 1, 0)
                );
            }
        }
        return grid;
    }

    private WeeklyBatchContext loadWeeklyBatchContext(
        Integer idKelas,
        Kelas kelas,
        String semester,
        Integer idKelompok,
        LocalDate monday,
        LocalDate friday,
        String requestedDosenId,
        boolean isPekanUjian
    ) {
        List<Kuliah> kuliahKelasIni = kuliahRepository.findByKelas_IdKelas(idKelas);
        Set<String> dosenIds = kumpulkanDosenIds(requestedDosenId, kelas, kuliahKelasIni);
        // Pada pekan ujian (UTS/UAS), kuliah rutin tidak dimuat agar tidak menimbulkan bentrok palsu.
        List<Kuliah> kuliahDosenAllDays = muatKuliahDosenMingguan(dosenIds, semester, isPekanUjian);
        List<PengawasUjian> pengawasDosenWeek = muatPengawasMingguan(dosenIds, semester, monday, friday, isPekanUjian);
        List<Presentasi> presentasiWeekAll = presentasiRepository.findBySemesterAndTanggalBetweenWithDetails(
            semester, monday, friday
        );

        Set<String> groupNpms = npmKelompokTerpilih(
            anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas), idKelompok
        );
        List<PesertaKelas> pesertaMahasiswa = muatPesertaMahasiswa(groupNpms, semester);
        Set<Integer> studentMatkulBukaIds = idMatkulBukaMingguan(kelas, pesertaMahasiswa);
        List<Kuliah> kuliahMahasiswaAllDays = muatKuliahMahasiswaMingguan(
            idKelasPeserta(pesertaMahasiswa), semester, isPekanUjian
        );
        List<Ujian> ujianMahasiswaWeek = muatUjianMahasiswaMingguan(
            studentMatkulBukaIds, semester, monday, friday, isPekanUjian
        );
        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa = muatAnggotaSemuaKelas(groupNpms);

        return new WeeklyBatchContext(
            dosenIds,
            kuliahKelasIni,
            kuliahDosenAllDays,
            pengawasDosenWeek,
            presentasiWeekAll,
            pesertaMahasiswa,
            kuliahMahasiswaAllDays,
            ujianMahasiswaWeek,
            anggotaSemuaKelasMahasiswa,
            presentasiPerKelompok(presentasiRepository.findByKelasIdWithDetails(idKelas)),
            pesertaPerKelas(pesertaMahasiswa),
            pesertaPerMatkulBuka(pesertaMahasiswa),
            anggotaPerKelompok(anggotaSemuaKelasMahasiswa)
        );
    }

    private List<Kuliah> muatKuliahDosenMingguan(Set<String> dosenIds, String semester, boolean isPekanUjian) {
        if (isPekanUjian || dosenIds.isEmpty()) {
            return Collections.emptyList();
        }
        return kuliahRepository.findByDosenIdsAndSemesterWithDetails(dosenIds, semester);
    }

    private List<PengawasUjian> muatPengawasMingguan(
        Set<String> dosenIds,
        String semester,
        LocalDate monday,
        LocalDate friday,
        boolean isPekanUjian
    ) {
        if (!isPekanUjian || dosenIds.isEmpty()) {
            return Collections.emptyList();
        }
        return pengawasUjianRepository.findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(
            semester, monday, friday, dosenIds
        );
    }

    private List<PesertaKelas> muatPesertaMahasiswa(Set<String> daftarNpm, String semester) {
        if (daftarNpm.isEmpty()) {
            return Collections.emptyList();
        }
        return pesertaKelasRepository.findByNpmInAndSemesterWithDetails(daftarNpm, semester);
    }

    private List<AnggotaKelompok> muatAnggotaSemuaKelas(Set<String> daftarNpm) {
        if (daftarNpm.isEmpty()) {
            return Collections.emptyList();
        }
        return anggotaKelompokRepository.findByMahasiswaNpmInWithDetails(daftarNpm);
    }

    private Set<Integer> idMatkulBukaMingguan(Kelas kelas, List<PesertaKelas> pesertaMahasiswa) {
        Set<Integer> ids = new LinkedHashSet<>();
        if (kelas.getMataKuliahBuka() != null) {
            ids.add(kelas.getMataKuliahBuka().getIdMatkulBuka());
        }
        ids.addAll(idMatkulBukaPeserta(pesertaMahasiswa));
        return ids;
    }

    private List<Kuliah> muatKuliahMahasiswaMingguan(Set<Integer> idKelas, String semester, boolean isPekanUjian) {
        if (isPekanUjian || idKelas.isEmpty()) {
            return Collections.emptyList();
        }
        return kuliahRepository.findByKelasIdsAndSemesterWithDetails(idKelas, semester);
    }

    private List<Ujian> muatUjianMahasiswaMingguan(
        Set<Integer> idMatkulBuka,
        String semester,
        LocalDate monday,
        LocalDate friday,
        boolean isPekanUjian
    ) {
        if (!isPekanUjian || idMatkulBuka.isEmpty()) {
            return Collections.emptyList();
        }
        return ujianRepository.findBySemesterAndTanggalBetweenAndMatkulBukaIds(
            semester, monday, friday, idMatkulBuka
        );
    }

    /** Dosen yang dianggap "sama": pemanggil, penanggung jawab, koordinator, dan pengajar kuliah kelas ini. */
    private Set<String> kumpulkanDosenIds(String requestedDosenId, Kelas kelas, List<Kuliah> kuliahKelasIni) {
        Set<String> dosenIds = new LinkedHashSet<>();
        if (requestedDosenId != null && !requestedDosenId.isBlank()) {
            dosenIds.add(requestedDosenId.trim());
        }
        if (kelas.getPenanggungJawab() != null && kelas.getPenanggungJawab().getNomorIndukDosen() != null) {
            dosenIds.add(kelas.getPenanggungJawab().getNomorIndukDosen());
        }
        if (kelas.getMataKuliahBuka() != null
            && kelas.getMataKuliahBuka().getKoordinator() != null
            && kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen() != null) {
            dosenIds.add(kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen());
        }
        for (Kuliah kuliah : kuliahKelasIni) {
            if (kuliah.getDosenPengajar() != null && kuliah.getDosenPengajar().getNomorIndukDosen() != null) {
                dosenIds.add(kuliah.getDosenPengajar().getNomorIndukDosen());
            }
        }
        return dosenIds;
    }

    private Set<String> npmKelompokTerpilih(List<AnggotaKelompok> anggotaKelas, Integer idKelompok) {
        Set<String> npms = new LinkedHashSet<>();
        for (AnggotaKelompok anggota : anggotaKelas) {
            if (anggota.getKelompok() == null || anggota.getMahasiswa() == null) {
                continue;
            }
            if (idKelompok == null || idKelompok.equals(anggota.getKelompok().getIdKelompok())) {
                npms.add(anggota.getMahasiswa().getNpm());
            }
        }
        return npms;
    }

    private Set<Integer> idKelasPeserta(List<PesertaKelas> pesertaList) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (PesertaKelas peserta : pesertaList) {
            if (peserta.getKelas() != null) {
                ids.add(peserta.getKelas().getIdKelas());
            }
        }
        return ids;
    }

    private Set<Integer> idMatkulBukaPeserta(List<PesertaKelas> pesertaList) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (PesertaKelas peserta : pesertaList) {
            if (peserta.getKelas() != null && peserta.getKelas().getMataKuliahBuka() != null) {
                ids.add(peserta.getKelas().getMataKuliahBuka().getIdMatkulBuka());
            }
        }
        return ids;
    }

    private Map<Integer, List<PesertaKelas>> pesertaPerKelas(List<PesertaKelas> pesertaList) {
        Map<Integer, List<PesertaKelas>> hasil = new HashMap<>();
        for (PesertaKelas peserta : pesertaList) {
            if (peserta.getKelas() != null) {
                hasil.computeIfAbsent(peserta.getKelas().getIdKelas(), id -> new ArrayList<>()).add(peserta);
            }
        }
        return hasil;
    }

    private Map<Integer, List<PesertaKelas>> pesertaPerMatkulBuka(List<PesertaKelas> pesertaList) {
        Map<Integer, List<PesertaKelas>> hasil = new HashMap<>();
        for (PesertaKelas peserta : pesertaList) {
            if (peserta.getKelas() != null && peserta.getKelas().getMataKuliahBuka() != null) {
                hasil.computeIfAbsent(peserta.getKelas().getMataKuliahBuka().getIdMatkulBuka(), id -> new ArrayList<>())
                    .add(peserta);
            }
        }
        return hasil;
    }

    private Map<Integer, List<AnggotaKelompok>> anggotaPerKelompok(List<AnggotaKelompok> anggotaList) {
        Map<Integer, List<AnggotaKelompok>> hasil = new HashMap<>();
        for (AnggotaKelompok anggota : anggotaList) {
            if (anggota.getKelompok() != null) {
                hasil.computeIfAbsent(anggota.getKelompok().getIdKelompok(), id -> new ArrayList<>()).add(anggota);
            }
        }
        return hasil;
    }

    private static Integer idMatkulBuka(Kelas kelas) {
        if (kelas.getMataKuliahBuka() == null) {
            return null;
        }
        return kelas.getMataKuliahBuka().getIdMatkulBuka();
    }

    private record PresentasiPadaSlot(
        Presentasi milikKelompokIni,
        List<Presentasi> milikDosen,
        List<String> intervalTerpakai
    ) {
    }

    private RawCell evaluateWeeklyCellState(
        KonteksSel sel,
        Kelas kelas,
        int durasiMenit,
        String namaMatkulKelas,
        LocalTime slotStart,
        LocalTime slotEnd
    ) {
        PresentasiPadaSlot presentasiSlot = cariPresentasiPadaSlot(sel, slotStart, slotEnd);
        List<String> bookedIntervals = presentasiSlot.intervalTerpakai();

        if (presentasiSlot.milikKelompokIni() != null) {
            return selTerjadwal(presentasiSlot.milikKelompokIni(), kelas, bookedIntervals);
        }
        if (!presentasiSlot.milikDosen().isEmpty()) {
            return selPresentasiDosen(
                sel, kelas, presentasiSlot.milikDosen(), durasiMenit, slotStart, slotEnd, bookedIntervals
            );
        }

        RawCell bentrok = cariSelBentrok(sel, slotStart, slotEnd, bookedIntervals);
        if (bentrok != null) {
            return bentrok;
        }

        RawCell prioritas = selPrioritasKelas(sel, namaMatkulKelas, slotStart, slotEnd, bookedIntervals);
        if (prioritas != null) {
            return prioritas;
        }
        return new RawCell("KOSONG", "Kosong", "", "", "", null, bookedIntervals);
    }

    private PresentasiPadaSlot cariPresentasiPadaSlot(KonteksSel sel, LocalTime slotStart, LocalTime slotEnd) {
        List<String> intervalTerpakai = new ArrayList<>();
        Presentasi milikKelompokIni = null;
        List<Presentasi> milikDosen = new ArrayList<>();

        for (Presentasi presentasi : sel.ctx().presentasiWeekAll()) {
            if (presentasi.getKelompok() == null || !sel.date().equals(presentasi.getTanggal())) {
                continue;
            }
            if (!isOverlapping(slotStart, slotEnd, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                continue;
            }
            String rentang = formatBookedRangeKey(presentasi.getJamMulai(), presentasi.getJamSelesai());
            if (!intervalTerpakai.contains(rentang)) {
                intervalTerpakai.add(rentang);
            }

            if (isKelompokAktif(sel, presentasi)) {
                milikKelompokIni = presentasi;
            } else if (isSameLecturerForPresentation(presentasi, sel.idKelas(), sel.ctx().dosenIds())) {
                milikDosen.add(presentasi);
            }
        }
        return new PresentasiPadaSlot(milikKelompokIni, milikDosen, intervalTerpakai);
    }

    private RawCell cariSelBentrok(
        KonteksSel sel,
        LocalTime slotStart,
        LocalTime slotEnd,
        List<String> bookedIntervals
    ) {
        RawCell bentrok = selBentrokDosen(sel, slotStart, slotEnd, bookedIntervals);
        if (bentrok != null) {
            return bentrok;
        }
        bentrok = selBentrokMahasiswa(sel, slotStart, slotEnd, bookedIntervals);
        if (bentrok != null) {
            return bentrok;
        }
        return selBentrokPresentasiMahasiswa(sel, slotStart, slotEnd, bookedIntervals);
    }

    private boolean isKelompokAktif(KonteksSel sel, Presentasi presentasi) {
        return sel.idKelompok() != null && sel.idKelompok().equals(presentasi.getKelompok().getIdKelompok());
    }

    private RawCell selTerjadwal(Presentasi presentasi, Kelas kelas, List<String> bookedIntervals) {
        String timeDotRange = presentasi.getJamMulai().format(DOT_TIME_FMT)
            + " - " + presentasi.getJamSelesai().format(DOT_TIME_FMT);
        return new RawCell(
            "TERJADWAL",
            "Terjadwal",
            "Kelompok " + nomorKelompok(presentasi.getKelompok()) + "\n"
                + resolveNamaMatkul(presentasi, kelas) + "\n" + timeDotRange,
            "",
            "",
            presentasi.getIdPresentasi(),
            bookedIntervals
        );
    }

    private RawCell selPresentasiDosen(
        KonteksSel sel,
        Kelas kelas,
        List<Presentasi> otherPresentations,
        int durasiMenit,
        LocalTime slotStart,
        LocalTime slotEnd,
        List<String> bookedIntervals
    ) {
        List<LocalTime[]> freeSubSlots = findFreeSubSlotsForHour(
            sel, slotStart, slotEnd, durasiMenit, bookedIntervals
        );
        List<OccupiedPresentationItem> occupiedItems = toOccupiedItems(otherPresentations, kelas);

        if (freeSubSlots.isEmpty()) {
            return buildAggregatedPresentationConflictCell(occupiedItems, bookedIntervals);
        }
        return buildPartialAvailableRawCell(occupiedItems, freeSubSlots, bookedIntervals);
    }

    private RawCell selBentrokDosen(KonteksSel sel, LocalTime slotStart, LocalTime slotEnd, List<String> bookedIntervals) {
        if (sel.isPekanUjian()) {
            for (PengawasUjian pengawas : sel.ctx().pengawasDosenWeek()) {
                Ujian ujian = pengawas.getUjian();
                if (ujian != null
                    && sel.date().equals(ujian.getTanggal())
                    && bukanMatkulKelas(sel, ujian.getMataKuliahBuka().getIdMatkulBuka())
                    && isOverlapping(slotStart, slotEnd, ujian.getJamMulai(), ujian.getJamSelesai())) {
                    String namaMk = resolveCourseName(ujian.getMataKuliahBuka().getMatakuliah());
                    return new RawCell(
                        "BENTROK_DOSEN", "Dosen Sibuk", "Mengawas Ujian " + namaMk, "", "", null, bookedIntervals
                    );
                }
            }
            return null;
        }

        for (Kuliah kuliah : sel.ctx().kuliahDosenAllDays()) {
            if (isKuliahKelasLain(sel, kuliah, slotStart, slotEnd)) {
                String namaMk = resolveCourseName(kuliah.getKelas().getMataKuliahBuka().getMatakuliah());
                String deskripsi = deskripsiMengajar(namaMk, kuliah.getKelas().getKodeKelas());
                return new RawCell("BENTROK_DOSEN", "Dosen Sibuk", deskripsi, "", "", null, bookedIntervals);
            }
        }
        return null;
    }

    private String deskripsiMengajar(String namaMk, String kodeKelas) {
        if (kodeKelas == null || kodeKelas.isBlank()) {
            return "Mengajar " + namaMk;
        }
        return "Mengajar " + namaMk + " (Kelas " + kodeKelas.trim() + ")";
    }

    private RawCell selBentrokMahasiswa(
        KonteksSel sel,
        LocalTime slotStart,
        LocalTime slotEnd,
        List<String> bookedIntervals
    ) {
        WeeklyBatchContext ctx = sel.ctx();
        if (sel.isPekanUjian()) {
            for (Ujian ujian : ctx.ujianMahasiswaWeek()) {
                Integer idMkb = ujian.getMataKuliahBuka().getIdMatkulBuka();
                if (!sel.date().equals(ujian.getTanggal())
                    || !bukanMatkulKelas(sel, idMkb)
                    || !isOverlapping(slotStart, slotEnd, ujian.getJamMulai(), ujian.getJamSelesai())) {
                    continue;
                }
                List<PesertaKelas> students = ctx.pesertaByMatkulBukaId().getOrDefault(idMkb, Collections.emptyList());
                if (!students.isEmpty()) {
                    String namaMk = resolveCourseName(ujian.getMataKuliahBuka().getMatakuliah());
                    String agenda = "Ujian " + ujian.getJenisUjian().toUpperCase() + " " + namaMk;
                    return selMahasiswaSibuk(joinStudentFirstNames(students), agenda, bookedIntervals);
                }
            }
            return null;
        }

        for (Kuliah kuliah : ctx.kuliahMahasiswaAllDays()) {
            if (!isKuliahKelasLain(sel, kuliah, slotStart, slotEnd)) {
                continue;
            }
            List<PesertaKelas> students = ctx.pesertaByKelasId()
                .getOrDefault(kuliah.getKelas().getIdKelas(), Collections.emptyList());
            if (!students.isEmpty()) {
                String namaMk = resolveCourseName(kuliah.getKelas().getMataKuliahBuka().getMatakuliah());
                return selMahasiswaSibuk(joinStudentFirstNames(students), "Kuliah " + namaMk, bookedIntervals);
            }
        }
        return null;
    }

    private RawCell selBentrokPresentasiMahasiswa(
        KonteksSel sel,
        LocalTime slotStart,
        LocalTime slotEnd,
        List<String> bookedIntervals
    ) {
        for (Presentasi presentasi : sel.ctx().presentasiWeekAll()) {
            if (presentasi.getKelompok() == null || !sel.date().equals(presentasi.getTanggal())) {
                continue;
            }
            if (isKelompokAktif(sel, presentasi)) {
                continue;
            }
            List<AnggotaKelompok> terdampak = sel.ctx().anggotaByKelompokAll()
                .getOrDefault(presentasi.getKelompok().getIdKelompok(), Collections.emptyList());
            if (terdampak.isEmpty()
                || !isOverlapping(slotStart, slotEnd, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                continue;
            }

            Set<String> firstNames = new LinkedHashSet<>();
            for (AnggotaKelompok anggota : terdampak) {
                if (anggota.getMahasiswa() != null && anggota.getMahasiswa().getNama() != null) {
                    firstNames.add(extractFirstName(anggota.getMahasiswa().getNama()));
                }
            }
            String namaMk = resolveCourseName(
                presentasi.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah()
            );
            return selMahasiswaSibuk(String.join(", ", firstNames), "Presentasi " + namaMk, bookedIntervals);
        }
        return null;
    }

    private RawCell selMahasiswaSibuk(String names, String agenda, List<String> bookedIntervals) {
        return new RawCell(
            "BENTROK_MAHASISWA",
            "Mahasiswa Sibuk",
            names + " (" + agenda + ")",
            names,
            agenda,
            null,
            bookedIntervals
        );
    }

    private RawCell selPrioritasKelas(
        KonteksSel sel,
        String namaMatkulKelas,
        LocalTime slotStart,
        LocalTime slotEnd,
        List<String> bookedIntervals
    ) {
        if (!sel.isPekanUjian()) {
            for (Kuliah kuliah : sel.ctx().kuliahKelasIni()) {
                if (isKuliahPadaHari(sel, kuliah)
                    && isOverlapping(slotStart, slotEnd, kuliah.getJamMulai(), kuliah.getJamSelesai())) {
                    return selPrioritas("Jam Reguler " + namaMatkulKelas, bookedIntervals);
                }
            }
            return null;
        }

        if (sel.idMatkulBukaKelas() == null) {
            return null;
        }
        for (Ujian ujian : sel.ctx().ujianMahasiswaWeek()) {
            if (sel.date().equals(ujian.getTanggal())
                && sel.idMatkulBukaKelas().equals(ujian.getMataKuliahBuka().getIdMatkulBuka())
                && isOverlapping(slotStart, slotEnd, ujian.getJamMulai(), ujian.getJamSelesai())) {
                return selPrioritas("Jadwal Ujian " + namaMatkulKelas, bookedIntervals);
            }
        }
        return null;
    }

    private RawCell selPrioritas(String badgeText, List<String> bookedIntervals) {
        return new RawCell("PRIORITAS_KELAS", badgeText, "Aman, Semua Bisa Hadir", "", "", null, bookedIntervals);
    }

    private boolean isKuliahPadaHari(KonteksSel sel, Kuliah kuliah) {
        return sel.hari().equals(kuliah.getHari());
    }

    private boolean isKuliahKelasLain(KonteksSel sel, Kuliah kuliah, LocalTime start, LocalTime end) {
        return isKuliahPadaHari(sel, kuliah)
            && !sel.idKelas().equals(kuliah.getKelas().getIdKelas())
            && isOverlapping(start, end, kuliah.getJamMulai(), kuliah.getJamSelesai());
    }

    private boolean bukanMatkulKelas(KonteksSel sel, Integer idMatkulBuka) {
        return sel.idMatkulBukaKelas() == null || !sel.idMatkulBukaKelas().equals(idMatkulBuka);
    }

    private String formatBookedRangeKey(LocalTime start, LocalTime end) {
        return start.format(TIME_FMT) + "-" + end.format(TIME_FMT);
    }

    private record OccupiedPresentationItem(
        Integer idPresentasi,
        String groupName,
        String courseName,
        LocalTime startTime,
        LocalTime endTime
    ) {
    }

    private List<OccupiedPresentationItem> toOccupiedItems(List<Presentasi> presentations, Kelas fallbackKelas) {
        List<OccupiedPresentationItem> items = new ArrayList<>(presentations.size());
        for (Presentasi presentasi : presentations) {
            items.add(new OccupiedPresentationItem(
                presentasi.getIdPresentasi(),
                "Kelompok " + nomorKelompok(presentasi.getKelompok()),
                resolveNamaMatkul(presentasi, fallbackKelas),
                presentasi.getJamMulai(),
                presentasi.getJamSelesai()
            ));
        }
        return items;
    }

    private List<OccupiedPresentationItem> urutkanWaktu(List<OccupiedPresentationItem> items) {
        List<OccupiedPresentationItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(OccupiedPresentationItem::startTime)
            .thenComparing(OccupiedPresentationItem::endTime));
        return sorted;
    }

    private RawCell buildAggregatedPresentationConflictCell(
        List<OccupiedPresentationItem> items,
        List<String> bookedIntervals
    ) {
        List<OccupiedPresentationItem> sorted = urutkanWaktu(items);
        String groupsLabel = formatAggregatedGroupNames(sorted);
        String coursesLabel = formatAggregatedCourseNames(sorted);
        String timeRangeLabel = mergeDotIntervals(sorted);

        Integer firstId = null;
        if (!sorted.isEmpty()) {
            firstId = sorted.get(0).idPresentasi();
        }

        return new RawCell(
            "BENTROK_DOSEN",
            "Dosen Sibuk",
            "Menguji " + groupsLabel + "\n" + coursesLabel + "\n" + timeRangeLabel,
            "",
            "",
            firstId,
            bookedIntervals
        );
    }

    private RawCell buildPartialAvailableRawCell(
        List<OccupiedPresentationItem> occupiedItems,
        List<LocalTime[]> freeSubSlots,
        List<String> bookedIntervals
    ) {
        List<OccupiedPresentationItem> sorted = urutkanWaktu(occupiedItems);

        List<String> freeDotStrings = new ArrayList<>();
        for (LocalTime[] free : freeSubSlots) {
            freeDotStrings.add(free[0].format(DOT_TIME_FMT) + " - " + free[1].format(DOT_TIME_FMT));
        }
        String primaryLabel = "Kosong (" + String.join(", ", freeDotStrings) + ")";
        String secondaryInfo = "Terisi: " + formatAggregatedGroupNames(sorted) + " \u00b7 " + mergeDotIntervals(sorted);

        return new RawCell("TERSEDIA_SEBAGIAN", primaryLabel, secondaryInfo, "", "", null, bookedIntervals);
    }

    private String formatAggregatedGroupNames(List<OccupiedPresentationItem> sorted) {
        Set<String> uniqueGroups = new LinkedHashSet<>();
        for (OccupiedPresentationItem presentasiTerisi : sorted) {
            if (presentasiTerisi.groupName() != null && !presentasiTerisi.groupName().isBlank()) {
                uniqueGroups.add(presentasiTerisi.groupName());
            }
        }
        List<String> groups = new ArrayList<>(uniqueGroups);
        int jumlah = groups.size();
        if (jumlah == 0) {
            return "Kelompok";
        }
        if (jumlah == 1) {
            return groups.get(0);
        }
        if (jumlah == 2) {
            return groups.get(0) + " & " + groups.get(1);
        }
        return String.join(", ", groups.subList(0, jumlah - 1)) + " & " + groups.get(jumlah - 1);
    }

    private String formatAggregatedCourseNames(List<OccupiedPresentationItem> sorted) {
        Set<String> uniqueCourses = new LinkedHashSet<>();
        for (OccupiedPresentationItem presentasiTerisi : sorted) {
            if (presentasiTerisi.courseName() != null && !presentasiTerisi.courseName().isBlank()) {
                uniqueCourses.add(presentasiTerisi.courseName());
            }
        }
        if (uniqueCourses.isEmpty()) {
            return "Mata Kuliah";
        }
        return String.join(" & ", uniqueCourses);
    }

    private String mergeDotIntervals(List<OccupiedPresentationItem> sorted) {
        if (sorted.isEmpty()) {
            return "";
        }
        List<LocalTime[]> merged = new ArrayList<>();
        LocalTime curStart = sorted.get(0).startTime();
        LocalTime curEnd = sorted.get(0).endTime();

        for (int i = 1; i < sorted.size(); i++) {
            LocalTime nextStart = sorted.get(i).startTime();
            LocalTime nextEnd = sorted.get(i).endTime();
            if (nextStart.isAfter(curEnd)) {
                merged.add(new LocalTime[]{curStart, curEnd});
                curStart = nextStart;
                curEnd = nextEnd;
            } else if (nextEnd.isAfter(curEnd)) {
                curEnd = nextEnd;
            }
        }
        merged.add(new LocalTime[]{curStart, curEnd});

        List<String> formatted = new ArrayList<>(merged.size());
        for (LocalTime[] interval : merged) {
            formatted.add(interval[0].format(DOT_TIME_FMT) + " - " + interval[1].format(DOT_TIME_FMT));
        }
        return String.join(", ", formatted);
    }

    private boolean isSameLecturerForPresentation(Presentasi presentasi, Integer idKelas, Set<String> dosenIds) {
        if (presentasi == null || presentasi.getKelompok() == null || presentasi.getKelompok().getKelas() == null) {
            return false;
        }
        Kelas kelasPresentasi = presentasi.getKelompok().getKelas();
        if (idKelas != null && idKelas.equals(kelasPresentasi.getIdKelas())) {
            return true;
        }
        return diajarOlehDosen(kelasPresentasi, dosenIds);
    }

    private boolean diajarOlehDosen(Kelas kelas, Set<String> dosenIds) {
        if (kelas.getPenanggungJawab() != null && dosenIds.contains(kelas.getPenanggungJawab().getNomorIndukDosen())) {
            return true;
        }
        return kelas.getMataKuliahBuka() != null
            && kelas.getMataKuliahBuka().getKoordinator() != null
            && dosenIds.contains(kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen());
    }

    private List<LocalTime[]> findFreeSubSlotsForHour(
        KonteksSel sel,
        LocalTime slotStart,
        LocalTime slotEnd,
        int durasiMenit,
        List<String> bookedIntervals
    ) {
        List<LocalTime[]> freeSlots = new ArrayList<>();
        int effectiveDurasi = durasiMenit;
        if (durasiMenit <= 0) {
            effectiveDurasi = DURASI_DEFAULT_MENIT;
        }
        int stepMinutes = Math.min(effectiveDurasi, LANGKAH_MAKSIMAL_MENIT);

        LocalTime cursor = slotStart;
        while (!cursor.plusMinutes(effectiveDurasi).isAfter(slotEnd)) {
            LocalTime subStart = cursor;
            LocalTime subEnd = cursor.plusMinutes(effectiveDurasi);
            if (hasSubSlotConflict(sel, subStart, subEnd)) {
                String blockedKey = formatBookedRangeKey(subStart, subEnd);
                if (!bookedIntervals.contains(blockedKey)) {
                    bookedIntervals.add(blockedKey);
                }
            } else {
                freeSlots.add(new LocalTime[]{subStart, subEnd});
            }
            cursor = cursor.plusMinutes(stepMinutes);
        }
        return freeSlots;
    }

    private boolean hasSubSlotConflict(KonteksSel sel, LocalTime subStart, LocalTime subEnd) {
        WeeklyBatchContext ctx = sel.ctx();
        if (hasPresentasiConflict(sel, subStart, subEnd)) {
            return true;
        }

        if (sel.isPekanUjian()) {
            return hasUjianConflict(sel, subStart, subEnd);
        }
        for (Kuliah kuliah : ctx.kuliahDosenAllDays()) {
            if (isKuliahKelasLain(sel, kuliah, subStart, subEnd)) {
                return true;
            }
        }
        for (Kuliah kuliah : ctx.kuliahMahasiswaAllDays()) {
            if (isKuliahKelasLain(sel, kuliah, subStart, subEnd)
                && !ctx.pesertaByKelasId().getOrDefault(kuliah.getKelas().getIdKelas(), Collections.emptyList()).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPresentasiConflict(KonteksSel sel, LocalTime subStart, LocalTime subEnd) {
        for (Presentasi presentasi : sel.ctx().presentasiWeekAll()) {
            if (presentasi.getKelompok() == null || !sel.date().equals(presentasi.getTanggal())) {
                continue;
            }
            if (!isOverlapping(subStart, subEnd, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                continue;
            }
            if (isKelompokAktif(sel, presentasi)) {
                continue;
            }
            if (isSameLecturerForPresentation(presentasi, sel.idKelas(), sel.ctx().dosenIds())) {
                return true;
            }
            List<AnggotaKelompok> anggota = sel.ctx().anggotaByKelompokAll()
                .getOrDefault(presentasi.getKelompok().getIdKelompok(), Collections.emptyList());
            if (!anggota.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasUjianConflict(KonteksSel sel, LocalTime subStart, LocalTime subEnd) {
        for (PengawasUjian pengawas : sel.ctx().pengawasDosenWeek()) {
            Ujian ujian = pengawas.getUjian();
            if (ujian != null && sel.date().equals(ujian.getTanggal())
                && bukanMatkulKelas(sel, ujian.getMataKuliahBuka().getIdMatkulBuka())
                && isOverlapping(subStart, subEnd, ujian.getJamMulai(), ujian.getJamSelesai())) {
                return true;
            }
        }
        for (Ujian ujian : sel.ctx().ujianMahasiswaWeek()) {
            Integer idMkb = ujian.getMataKuliahBuka().getIdMatkulBuka();
            if (sel.date().equals(ujian.getTanggal())
                && bukanMatkulKelas(sel, idMkb)
                && isOverlapping(subStart, subEnd, ujian.getJamMulai(), ujian.getJamSelesai())
                && !sel.ctx().pesertaByMatkulBukaId().getOrDefault(idMkb, Collections.emptyList()).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Posisi sel yang sedang dievaluasi pada matriks mingguan: konteks pekan, kelas, kelompok, dan hari. */
    private record KonteksSel(
        WeeklyBatchContext ctx,
        Integer idKelas,
        Integer idMatkulBukaKelas,
        Integer idKelompok,
        boolean isPekanUjian,
        Short hari,
        LocalDate date
    ) {
    }

    /** Menyatukan sel berurutan yang isinya sama menjadi satu blok (rowspan). */
    private record BlokMatriks(int[][] rowSpans, boolean[][] skip, LocalTime[][] blockEnd) {
    }

    private List<BarisMatriksMingguanDTO> buildMergedRowsWithRowSpan(
        RawCell[][] grid,
        List<HariMingguanDTO> hariList
    ) {
        BlokMatriks blok = gabungkanBlok(grid);

        List<BarisMatriksMingguanDTO> rows = new ArrayList<>(GRID_JUMLAH_JAM_MINGGUAN);
        for (int h = 0; h < GRID_JUMLAH_JAM_MINGGUAN; h++) {
            String rowStartStr = LocalTime.of(GRID_JAM_MULAI + h, 0).format(TIME_FMT);
            String rowEndStr = LocalTime.of(GRID_JAM_MULAI + h + 1, 0).format(TIME_FMT);
            String labelWaktu = rowStartStr + " - " + rowEndStr;

            List<SelMatriksMingguanDTO> cells = new ArrayList<>(GRID_JUMLAH_HARI);
            for (int d = 0; d < GRID_JUMLAH_HARI; d++) {
                cells.add(buatSelMingguan(hariList.get(d), grid[h][d], blok, h, d, rowStartStr, rowEndStr, labelWaktu));
            }
            rows.add(new BarisMatriksMingguanDTO(rowStartStr, rowEndStr, labelWaktu, cells));
        }
        return rows;
    }

    private BlokMatriks gabungkanBlok(RawCell[][] grid) {
        int[][] rowSpans = new int[GRID_JUMLAH_JAM_MINGGUAN][GRID_JUMLAH_HARI];
        boolean[][] skip = new boolean[GRID_JUMLAH_JAM_MINGGUAN][GRID_JUMLAH_HARI];
        LocalTime[][] blockEnd = new LocalTime[GRID_JUMLAH_JAM_MINGGUAN][GRID_JUMLAH_HARI];

        for (int d = 0; d < GRID_JUMLAH_HARI; d++) {
            int h = 0;
            while (h < GRID_JUMLAH_JAM_MINGGUAN) {
                RawCell current = grid[h][d];
                int span = 1;
                if (!"KOSONG".equals(current.status())) {
                    while (h + span < GRID_JUMLAH_JAM_MINGGUAN && isSameMergeableBlock(current, grid[h + span][d])) {
                        skip[h + span][d] = true;
                        rowSpans[h + span][d] = 0;
                        span++;
                    }
                }
                rowSpans[h][d] = span;
                blockEnd[h][d] = LocalTime.of(GRID_JAM_MULAI + h + span, 0);
                h += span;
            }
        }
        return new BlokMatriks(rowSpans, skip, blockEnd);
    }

    private SelMatriksMingguanDTO buatSelMingguan(
        HariMingguanDTO hari,
        RawCell selMentah,
        BlokMatriks blok,
        int indexJam,
        int indexHari,
        String rowStartStr,
        String rowEndStr,
        String labelWaktu
    ) {
        List<String> intervals = Collections.emptyList();
        if (selMentah.intervalTerpakai() != null) {
            intervals = selMentah.intervalTerpakai();
        }

        String endStr = rowEndStr;
        String label = labelWaktu;
        int rowSpan = 0;
        boolean isSkipped = blok.skip()[indexJam][indexHari];
        if (!isSkipped) {
            endStr = blok.blockEnd()[indexJam][indexHari].format(TIME_FMT);
            label = rowStartStr + " - " + endStr;
            rowSpan = blok.rowSpans()[indexJam][indexHari];
        }

        return new SelMatriksMingguanDTO(
            hari.hariKe(),
            hari.namaHari(),
            hari.tanggal(),
            hari.labelLengkap(),
            rowStartStr,
            endStr,
            label,
            selMentah.status(),
            selMentah.badgeText(),
            selMentah.deskripsi(),
            selMentah.daftarMahasiswaBentrok(),
            selMentah.namaAgendaBentrok(),
            rowSpan,
            isSkipped,
            selMentah.idPresentasiTerjadwal(),
            intervals
        );
    }

    private boolean isSameMergeableBlock(RawCell a, RawCell b) {
        if (a == null || b == null) {
            return false;
        }
        return Objects.equals(a.status(), b.status())
            && Objects.equals(a.badgeText(), b.badgeText())
            && Objects.equals(a.deskripsi(), b.deskripsi());
    }

    private String joinStudentFirstNames(List<PesertaKelas> pesertaList) {
        Set<String> names = new LinkedHashSet<>();
        for (PesertaKelas peserta : pesertaList) {
            if (peserta.getMahasiswa() != null && peserta.getMahasiswa().getNama() != null) {
                names.add(extractFirstName(peserta.getMahasiswa().getNama()));
            }
        }
        return String.join(", ", names);
    }

    private String extractFirstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Mahasiswa";
        }
        String trimmed = fullName.trim();
        int indexSpasi = trimmed.indexOf(' ');
        if (indexSpasi > 0) {
            return trimmed.substring(0, indexSpasi);
        }
        return trimmed;
    }

    private String resolveNamaMatkul(Presentasi presentasi, Kelas fallbackKelas) {
        Kelas kelas = fallbackKelas;
        if (presentasi != null && presentasi.getKelompok() != null && presentasi.getKelompok().getKelas() != null) {
            kelas = presentasi.getKelompok().getKelas();
        }
        if (kelas != null && kelas.getMataKuliahBuka() != null && kelas.getMataKuliahBuka().getMatakuliah() != null) {
            String nama = kelas.getMataKuliahBuka().getMatakuliah().getNama();
            if (nama != null && !nama.isBlank()) {
                return nama;
            }
        }
        return "Mata Kuliah";
    }

    private String resolveCourseName(MataKuliah mataKuliah) {
        if (mataKuliah != null && mataKuliah.getNama() != null && !mataKuliah.getNama().isBlank()) {
            return mataKuliah.getNama().trim();
        }
        return "Mata Kuliah";
    }

    private String resolveDefaultRuanganKelas(List<Kuliah> kuliahList) {
        if (kuliahList == null) {
            return null;
        }
        for (Kuliah kuliah : kuliahList) {
            String ruangan = ruanganBermakna(kuliah.getRuangan());
            if (ruangan != null) {
                return ruangan;
            }
        }
        return null;
    }

    @Transactional(readOnly = true)
    public MatriksPenjadwalanResponseDTO getMatriksHarian(
        Integer idKelas,
        String ruangan,
        LocalDate tanggal,
        Integer idKelompokFilter,
        String dosenId
    ) {
        if (idKelas == null) {
            throw new IllegalArgumentException("Kelas wajib dipilih.");
        }
        String targetRuangan = ruanganWajib(ruangan);
        LocalDate targetTanggal = tanggal;
        if (targetTanggal == null) {
            targetTanggal = LocalDate.now();
        }

        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> DosenException.notFound("Kelas tidak ditemukan."));
        List<Kelompok> dbKelompok = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);

        BatchConflictContext context = loadBatchConflictContext(
            idKelas, kelas, dbKelompok, idKelompokFilter, targetRuangan, targetTanggal, dosenId
        );

        MataKuliah mataKuliah = kelas.getMataKuliahBuka().getMatakuliah();
        String namaKelas = mataKuliah.getIdMatkul() + " - " + mataKuliah.getNama()
            + " (Kelas " + kelas.getKodeKelas() + ")";

        List<SlotMatriksDTO> slots = new ArrayList<>();
        for (int hour = GRID_JAM_MULAI; hour < GRID_JAM_AKHIR_HARIAN; hour++) {
            slots.add(buatSlotHarian(
                context, idKelas, idKelompokFilter, targetRuangan, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0)
            ));
        }

        return new MatriksPenjadwalanResponseDTO(
            idKelas,
            namaKelas,
            targetRuangan,
            targetTanggal.toString(),
            KalenderPekanHelper.namaHari(targetTanggal.getDayOfWeek().getValue()),
            slots
        );
    }

    private SlotMatriksDTO buatSlotHarian(
        BatchConflictContext context,
        Integer idKelas,
        Integer idKelompokFilter,
        String ruangan,
        LocalTime slotStart,
        LocalTime slotEnd
    ) {
        String startStr = slotStart.format(TIME_FMT);
        String endStr = slotEnd.format(TIME_FMT);
        String label = startStr + " - " + endStr;

        Presentasi presentasiKelas = findClassPresentasiInSlot(context, idKelas, ruangan, slotStart, slotEnd);
        if (presentasiKelas != null) {
            return new SlotMatriksDTO(
                startStr,
                endStr,
                label,
                "TERISI",
                null,
                Collections.emptyList(),
                toPresentasiTerjadwalDTO(presentasiKelas, context)
            );
        }

        List<KonflikDetailDTO> conflicts = evaluateSlotConflicts(
            context, idKelompokFilter, ruangan, slotStart, slotEnd, false
        );
        if (conflicts.isEmpty()) {
            return new SlotMatriksDTO(startStr, endStr, label, "TERSEDIA", null, Collections.emptyList(), null);
        }
        return new SlotMatriksDTO(
            startStr, endStr, label, "BENTROK", conflicts.get(0).deskripsi(), conflicts, null
        );
    }

    @Transactional(readOnly = true)
    public CekBentrokResponseDTO cekBentrok(CekBentrokRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Permintaan pengecekan bentrok tidak boleh kosong.");
        }
        if (request.idKelas() == null) {
            throw new IllegalArgumentException("Kelas wajib dipilih.");
        }
        Integer idKelas = request.idKelas();
        Integer idKelompok = request.idKelompok();
        String ruangan = ruanganWajib(request.ruangan());
        LocalDate tanggal = parseTanggalWajib(request.tanggal());
        LocalTime jamMulai = parseJamWajib(request.jamMulai());

        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> DosenException.notFound("Kelas tidak ditemukan."));
        List<Kelompok> dbKelompok = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        Kelompok selectedKelompok = findKelompokById(dbKelompok, idKelompok);

        int durasi;
        if (punyaDurasi(selectedKelompok)) {
            durasi = selectedKelompok.getDurasiPresentasi();
        } else {
            durasi = durasiAtauDefault(request.durasiMenit());
        }
        LocalTime jamSelesai = jamMulai.plusMinutes(durasi);

        BatchConflictContext context = loadBatchConflictContext(
            idKelas, kelas, dbKelompok, idKelompok, ruangan, tanggal, dosenPemanggil(request.dosenId())
        );
        List<KonflikDetailDTO> conflicts = evaluateSlotConflicts(
            context, idKelompok, ruangan, jamMulai, jamSelesai, true
        );

        return new CekBentrokResponseDTO(
            !conflicts.isEmpty(),
            jamMulai.format(TIME_FMT),
            jamSelesai.format(TIME_FMT),
            durasi,
            conflicts
        );
    }

    private record JadwalWaktu(int durasi, LocalTime jamSelesai) {
    }

    public PresentasiTerjadwalDTO simpanPresentasi(SimpanPresentasiRequestDTO request) {
        if (request == null || request.idKelompok() == null) {
            throw new IllegalArgumentException("Kelompok wajib dipilih sebelum menyimpan jadwal presentasi.");
        }

        Kelompok kelompok = kelompokRepository.findById(request.idKelompok())
            .orElseThrow(() -> DosenException.notFound("Kelompok tidak ditemukan."));
        Integer idKelas = tentukanIdKelas(request, kelompok);
        ensureSemesterTerbaru(kelompok.getKelas());

        String ruangan = ruanganWajib(pilihRuangan(request));
        LocalDate tanggal = parseTanggalWajib(request.tanggal());
        LocalTime jamMulai = parseJamWajib(request.jamMulai());
        JadwalWaktu waktu = hitungJadwalWaktu(kelompok, request, jamMulai);

        CekBentrokResponseDTO hasilCek = cekBentrok(new CekBentrokRequestDTO(
            idKelas,
            request.idKelompok(),
            ruangan,
            tanggal.toString(),
            jamMulai.format(TIME_FMT),
            waktu.durasi(),
            request.dosenId()
        ));
        tolakJikaBentrokMemblokir(hasilCek, Boolean.TRUE.equals(request.forceOverride()), jamMulai, waktu);

        Presentasi presentasi = new Presentasi();
        presentasi.setKelompok(kelompok);
        presentasi.setTanggal(tanggal);
        presentasi.setJamMulai(jamMulai);
        presentasi.setJamSelesai(waktu.jamSelesai());
        presentasi.setRuangan(ruangan);
        presentasi.setAdaBentrok(hasilCek.adaBentrok());
        presentasi.setCatatan(catatanBersih(request.catatan()));

        Presentasi saved = presentasiRepository.save(presentasi);
        return toPresentasiTerjadwalDTO(saved, kelompok, waktu.durasi());
    }

    private Integer tentukanIdKelas(SimpanPresentasiRequestDTO request, Kelompok kelompok) {
        Integer idKelasKelompok = null;
        if (kelompok.getKelas() != null) {
            idKelasKelompok = kelompok.getKelas().getIdKelas();
        }
        Integer idKelas = request.idKelas();
        if (idKelas == null) {
            idKelas = idKelasKelompok;
        }
        if (idKelas == null) {
            throw new IllegalArgumentException("Kelas wajib dipilih sebelum menyimpan jadwal presentasi.");
        }
        if (idKelasKelompok != null && !idKelasKelompok.equals(idKelas)) {
            throw new IllegalArgumentException("Kelompok yang dipilih bukan bagian dari kelas ini.");
        }
        return idKelas;
    }

    private String pilihRuangan(SimpanPresentasiRequestDTO request) {
        if (request.ruangan() != null && !request.ruangan().isBlank()) {
            return request.ruangan();
        }
        return request.idRuangan();
    }

    private JadwalWaktu hitungJadwalWaktu(Kelompok kelompok, SimpanPresentasiRequestDTO request, LocalTime jamMulai) {
        if (punyaDurasi(kelompok)) {
            int durasiKelompok = kelompok.getDurasiPresentasi();
            return new JadwalWaktu(durasiKelompok, jamMulai.plusMinutes(durasiKelompok));
        }

        int durasi = durasiAtauDefault(request.durasiMenit());
        LocalTime jamSelesai = parseTimeOrDefault(request.jamSelesai(), jamMulai.plusMinutes(durasi));
        if (!jamSelesai.isAfter(jamMulai)) {
            return new JadwalWaktu(durasi, jamMulai.plusMinutes(durasi));
        }
        return new JadwalWaktu(computeDurationMinutes(jamMulai, jamSelesai, durasi), jamSelesai);
    }

    private void tolakJikaBentrokMemblokir(
        CekBentrokResponseDTO hasilCek,
        boolean forceOverride,
        LocalTime jamMulai,
        JadwalWaktu waktu
    ) {
        if (!hasilCek.adaBentrok()) {
            return;
        }
        List<KonflikDetailDTO> blockingConflicts = new ArrayList<>();
        for (KonflikDetailDTO konflik : hasilCek.konflikList()) {
            if (!forceOverride || "KELOMPOK".equals(konflik.dimensi()) || "DOSEN".equals(konflik.dimensi())) {
                blockingConflicts.add(konflik);
            }
        }
        if (blockingConflicts.isEmpty()) {
            return;
        }
        throw new ConflictScheduleException(
            blockingConflicts.get(0).deskripsi(),
            new CekBentrokResponseDTO(
                true,
                jamMulai.format(TIME_FMT),
                waktu.jamSelesai().format(TIME_FMT),
                waktu.durasi(),
                blockingConflicts
            )
        );
    }

    private String catatanBersih(String catatan) {
        if (catatan == null || catatan.isBlank()) {
            return null;
        }
        return catatan.trim();
    }

    private PresentasiTerjadwalDTO toPresentasiTerjadwalDTO(Presentasi saved, Kelompok kelompok, int durasi) {
        List<AnggotaItemDTO> anggotaDtos = new ArrayList<>();
        for (AnggotaKelompok anggota : anggotaKelompokRepository.findByKelompok_IdKelompok(kelompok.getIdKelompok())) {
            if (anggota.getMahasiswa() != null) {
                anggotaDtos.add(new AnggotaItemDTO(anggota.getMahasiswa().getNpm(), anggota.getMahasiswa().getNama()));
            }
        }

        Kelas kelas = kelompok.getKelas();
        String topik = kelompok.getTopik();
        if (topik == null) {
            topik = "Kelompok " + kelompok.getNoKelompok();
        }

        return new PresentasiTerjadwalDTO(
            saved.getIdPresentasi(),
            kelompok.getIdKelompok(),
            nomorKelompok(kelompok),
            topik,
            saved.getTanggal().toString(),
            saved.getJamMulai().format(TIME_FMT),
            saved.getJamSelesai().format(TIME_FMT),
            saved.getRuangan(),
            durasi,
            saved.getCatatan(),
            kodeKelas(kelas),
            namaMatkulKelas(kelas, null),
            anggotaDtos
        );
    }

    public void hapusPresentasi(Integer idPresentasi) {
        if (idPresentasi == null) {
            throw new IllegalArgumentException("ID jadwal presentasi tidak valid.");
        }
        Optional<Presentasi> existing = presentasiRepository.findById(idPresentasi);
        if (existing.isEmpty()) {
            return;
        }
        Presentasi presentasi = existing.get();
        if (presentasi.getKelompok() != null) {
            ensureSemesterTerbaru(presentasi.getKelompok().getKelas());
        }
        presentasiRepository.deleteById(idPresentasi);
    }

    /**
     * Batch-loads all 4 dimensions of schedule data in fixed queries without N+1 loops.
     */
    private BatchConflictContext loadBatchConflictContext(
        Integer idKelas,
        Kelas kelas,
        List<Kelompok> kelompokList,
        Integer idKelompokFilter,
        String ruangan,
        LocalDate tanggal,
        String requestedDosenId
    ) {
        Short hari = nomorHari(tanggal.getDayOfWeek().getValue());
        String semester = resolveSemesterKelas(kelas);
        boolean isPekanUjian = isPekanUjianPadaTanggal(semester, tanggal);

        List<Kuliah> kuliahKelasIni = kuliahRepository.findByKelas_IdKelas(idKelas);
        Set<String> dosenIds = kumpulkanDosenIds(requestedDosenId, kelas, kuliahKelasIni);
        List<Kuliah> kuliahDosen = muatKuliahDosenHarian(hari, dosenIds, semester, isPekanUjian);
        List<PengawasUjian> pengawasDosen = muatPengawasDosenHarian(dosenIds, semester, tanggal);
        List<Presentasi> presentasiTanggalAll = presentasiRepository.findBySemesterAndTanggalWithDetails(semester, tanggal);

        List<AnggotaKelompok> anggotaKelas = anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas);
        Set<String> targetNpms = npmKelompokTerpilih(anggotaKelas, idKelompokFilter);
        List<PesertaKelas> pesertaMahasiswa = muatPesertaMahasiswa(targetNpms, semester);
        List<Kuliah> kuliahMahasiswa = muatKuliahMahasiswaHarian(
            hari, idKelasPeserta(pesertaMahasiswa), semester, isPekanUjian
        );
        List<Ujian> ujianMahasiswa = muatUjianMahasiswaHarian(idMatkulBukaPeserta(pesertaMahasiswa), semester, tanggal);
        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa = muatAnggotaSemuaKelas(targetNpms);
        List<Presentasi> presentasiMahasiswa = muatPresentasiMahasiswaHarian(
            anggotaSemuaKelasMahasiswa, semester, tanggal
        );

        List<Kuliah> kuliahRuangan = muatKuliahRuanganHarian(hari, ruangan, semester, isPekanUjian);
        List<Ujian> ujianRuangan = ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails(semester, tanggal, ruangan);
        List<Presentasi> presentasiRuangan = presentasiRepository
            .findBySemesterAndTanggalAndRuanganWithDetails(semester, tanggal, ruangan);

        return new BatchConflictContext(
            idKelas,
            dosenIds,
            kelompokPerId(kelompokList),
            anggotaItemPerKelompok(anggotaKelas),
            kuliahDosen,
            pengawasDosen,
            presentasiTanggalAll,
            pesertaMahasiswa,
            kuliahMahasiswa,
            ujianMahasiswa,
            anggotaSemuaKelasMahasiswa,
            presentasiMahasiswa,
            kuliahRuangan,
            ujianRuangan,
            presentasiRuangan,
            presentasiPerKelompok(presentasiRepository.findByKelasIdWithDetails(idKelas))
        );
    }

    private boolean isPekanUjianPadaTanggal(String semester, LocalDate tanggal) {
        if (semester.isEmpty()) {
            return false;
        }
        return KalenderPekanHelper.bangunRentangUjian(ujianRepository.findRentangTanggalUjianBySemester(semester))
            .klasifikasiPekan(tanggal)
            .isPekanUjian();
    }

    private List<Kuliah> muatKuliahDosenHarian(Short hari, Set<String> dosenIds, String semester, boolean isPekanUjian) {
        if (isPekanUjian || dosenIds.isEmpty()) {
            return Collections.emptyList();
        }
        return kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(hari, dosenIds, semester);
    }

    private List<PengawasUjian> muatPengawasDosenHarian(Set<String> dosenIds, String semester, LocalDate tanggal) {
        if (dosenIds.isEmpty()) {
            return Collections.emptyList();
        }
        return pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(semester, tanggal, dosenIds);
    }

    private List<Kuliah> muatKuliahMahasiswaHarian(
        Short hari,
        Set<Integer> idKelas,
        String semester,
        boolean isPekanUjian
    ) {
        if (isPekanUjian || idKelas.isEmpty()) {
            return Collections.emptyList();
        }
        return kuliahRepository.findByHariAndKelasIdsAndSemesterWithDetails(hari, idKelas, semester);
    }

    private List<Ujian> muatUjianMahasiswaHarian(Set<Integer> idMatkulBuka, String semester, LocalDate tanggal) {
        if (idMatkulBuka.isEmpty()) {
            return Collections.emptyList();
        }
        return ujianRepository.findBySemesterAndTanggalAndMatkulBukaIds(semester, tanggal, idMatkulBuka);
    }

    private List<Presentasi> muatPresentasiMahasiswaHarian(
        List<AnggotaKelompok> anggotaSemuaKelas,
        String semester,
        LocalDate tanggal
    ) {
        Set<Integer> idKelompokMahasiswa = new LinkedHashSet<>();
        for (AnggotaKelompok anggota : anggotaSemuaKelas) {
            if (anggota.getKelompok() != null) {
                idKelompokMahasiswa.add(anggota.getKelompok().getIdKelompok());
            }
        }
        if (idKelompokMahasiswa.isEmpty()) {
            return Collections.emptyList();
        }
        return presentasiRepository.findBySemesterAndTanggalAndKelompokIdsWithDetails(
            semester, tanggal, idKelompokMahasiswa
        );
    }

    private List<Kuliah> muatKuliahRuanganHarian(Short hari, String ruangan, String semester, boolean isPekanUjian) {
        if (isPekanUjian) {
            return Collections.emptyList();
        }
        return kuliahRepository.findByHariAndRuanganAndSemesterWithDetails(hari, ruangan, semester);
    }

    private static Map<Integer, Kelompok> kelompokPerId(List<Kelompok> kelompokList) {
        Map<Integer, Kelompok> hasil = new HashMap<>();
        for (Kelompok kelompok : kelompokList) {
            hasil.put(kelompok.getIdKelompok(), kelompok);
        }
        return hasil;
    }

    private Presentasi findClassPresentasiInSlot(
        BatchConflictContext context,
        Integer idKelas,
        String ruangan,
        LocalTime slotStart,
        LocalTime slotEnd
    ) {
        for (Presentasi presentasi : context.presentasiRuangan()) {
            if (presentasi.getKelompok() != null
                && presentasi.getKelompok().getKelas() != null
                && idKelas.equals(presentasi.getKelompok().getKelas().getIdKelas())
                && presentasi.getRuangan() != null
                && presentasi.getRuangan().equalsIgnoreCase(ruangan)
                && isOverlapping(slotStart, slotEnd, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                return presentasi;
            }
        }
        return null;
    }

    private List<KonflikDetailDTO> evaluateSlotConflicts(
        BatchConflictContext context,
        Integer idKelompok,
        String ruangan,
        LocalTime jamMulai,
        LocalTime jamSelesai,
        boolean checkKelompokAlreadyScheduled
    ) {
        DaftarKonflik konflik = new DaftarKonflik();

        if (checkKelompokAlreadyScheduled && idKelompok != null) {
            tambahKonflikKelompok(konflik, context, idKelompok);
        }
        tambahKonflikRuangan(konflik, context, idKelompok, ruangan, jamMulai, jamSelesai);
        tambahKonflikDosen(konflik, context, idKelompok, jamMulai, jamSelesai);
        tambahKonflikMahasiswa(konflik, context, idKelompok, jamMulai, jamSelesai);
        return konflik.daftar();
    }

    private void tambahKonflikKelompok(DaftarKonflik konflik, BatchConflictContext context, Integer idKelompok) {
        Presentasi existing = context.presentasiByKelompokId().get(idKelompok);
        if (existing == null) {
            return;
        }
        String desc = String.format(
            "Bentrok Kelompok: Kelompok %d sudah memiliki jadwal presentasi pada %s (%s - %s di %s)",
            nomorKelompok(context.kelompokById().get(idKelompok)),
            existing.getTanggal(),
            existing.getJamMulai().format(TIME_FMT),
            existing.getJamSelesai().format(TIME_FMT),
            existing.getRuangan()
        );
        konflik.tambah("KELOMPOK", "Bentrok Kelompok", desc);
    }

    private void tambahKonflikRuangan(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        String ruangan,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        tambahKonflikKuliahRuangan(konflik, context, ruangan, jamMulai, jamSelesai);
        tambahKonflikUjianRuangan(konflik, context, ruangan, jamMulai, jamSelesai);
        tambahKonflikPresentasiRuangan(konflik, context, idKelompok, ruangan, jamMulai, jamSelesai);
    }

    private void tambahKonflikKuliahRuangan(
        DaftarKonflik konflik,
        BatchConflictContext context,
        String ruangan,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        // Kuliah reguler kelas ini dikecualikan agar slot prioritas kelas tetap boleh dipakai.
        for (Kuliah kuliah : context.kuliahRuangan()) {
            if (context.idKelas().equals(kuliah.getKelas().getIdKelas())
                || !isOverlapping(jamMulai, jamSelesai, kuliah.getJamMulai(), kuliah.getJamSelesai())) {
                continue;
            }
            MataKuliah mataKuliah = kuliah.getKelas().getMataKuliahBuka().getMatakuliah();
            konflik.tambah("RUANGAN", "Bentrok Ruangan", String.format(
                "Bentrok Ruangan: %s terpakai kuliah reguler %s %s (%s - %s)",
                ruangan,
                mataKuliah.getIdMatkul(),
                mataKuliah.getNama(),
                kuliah.getJamMulai().format(TIME_FMT),
                kuliah.getJamSelesai().format(TIME_FMT)
            ));
        }
    }

    private void tambahKonflikUjianRuangan(
        DaftarKonflik konflik,
        BatchConflictContext context,
        String ruangan,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        for (Ujian ujian : context.ujianRuangan()) {
            if (!isOverlapping(jamMulai, jamSelesai, ujian.getJamMulai(), ujian.getJamSelesai())) {
                continue;
            }
            MataKuliah mataKuliah = ujian.getMataKuliahBuka().getMatakuliah();
            konflik.tambah("RUANGAN", "Bentrok Ruangan", String.format(
                "Bentrok Ruangan: %s terpakai %s %s %s (%s - %s)",
                ruangan,
                ujian.getJenisUjian(),
                mataKuliah.getIdMatkul(),
                mataKuliah.getNama(),
                ujian.getJamMulai().format(TIME_FMT),
                ujian.getJamSelesai().format(TIME_FMT)
            ));
        }
    }

    private void tambahKonflikPresentasiRuangan(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        String ruangan,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        for (Presentasi presentasi : context.presentasiRuangan()) {
            if (idKelompok != null && presentasi.getKelompok() != null
                && idKelompok.equals(presentasi.getKelompok().getIdKelompok())) {
                continue;
            }
            if (!isOverlapping(jamMulai, jamSelesai, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                continue;
            }
            String kodeMk = presentasi.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
            konflik.tambah("RUANGAN", "Bentrok Ruangan", String.format(
                "Bentrok Ruangan: %s telah digunakan presentasi Kelompok %d %s (%s - %s)",
                ruangan,
                nomorKelompok(presentasi.getKelompok()),
                kodeMk,
                presentasi.getJamMulai().format(TIME_FMT),
                presentasi.getJamSelesai().format(TIME_FMT)
            ));
        }
    }

    private void tambahKonflikDosen(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        tambahKonflikMengajarDosen(konflik, context, jamMulai, jamSelesai);
        tambahKonflikMengawasDosen(konflik, context, jamMulai, jamSelesai);
        tambahKonflikMengujiDosen(konflik, context, idKelompok, jamMulai, jamSelesai);
    }

    private void tambahKonflikMengajarDosen(
        DaftarKonflik konflik,
        BatchConflictContext context,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        for (Kuliah kuliah : context.kuliahDosen()) {
            if (context.idKelas().equals(kuliah.getKelas().getIdKelas())
                || !isOverlapping(jamMulai, jamSelesai, kuliah.getJamMulai(), kuliah.getJamSelesai())) {
                continue;
            }
            MataKuliah mataKuliah = kuliah.getKelas().getMataKuliahBuka().getMatakuliah();
            konflik.tambah("DOSEN", "Bentrok Dosen", String.format(
                "Bentrok Dosen: %s memiliki jadwal mengajar %s %s (%s - %s)",
                namaDosen(kuliah.getDosenPengajar()),
                mataKuliah.getIdMatkul(),
                mataKuliah.getNama(),
                kuliah.getJamMulai().format(TIME_FMT),
                kuliah.getJamSelesai().format(TIME_FMT)
            ));
        }
    }

    private void tambahKonflikMengawasDosen(
        DaftarKonflik konflik,
        BatchConflictContext context,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        for (PengawasUjian pengawas : context.pengawasDosen()) {
            Ujian ujian = pengawas.getUjian();
            if (ujian == null || !isOverlapping(jamMulai, jamSelesai, ujian.getJamMulai(), ujian.getJamSelesai())) {
                continue;
            }
            konflik.tambah("DOSEN", "Bentrok Dosen", String.format(
                "Bentrok Dosen: %s bertugas mengawas ujian %s %s (%s - %s)",
                namaDosen(pengawas.getDosen()),
                ujian.getJenisUjian(),
                ujian.getMataKuliahBuka().getMatakuliah().getIdMatkul(),
                ujian.getJamMulai().format(TIME_FMT),
                ujian.getJamSelesai().format(TIME_FMT)
            ));
        }
    }

    private void tambahKonflikMengujiDosen(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        for (Presentasi presentasi : context.presentasiTanggalAll()) {
            if (presentasi.getKelompok() == null || presentasi.getKelompok().getKelas() == null) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(presentasi.getKelompok().getIdKelompok())) {
                continue;
            }
            Kelas kelasPresentasi = presentasi.getKelompok().getKelas();
            if (diajarOlehDosen(kelasPresentasi, context.dosenIds())
                && isOverlapping(jamMulai, jamSelesai, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                konflik.tambah("DOSEN", "Bentrok Dosen", String.format(
                    "Bentrok Dosen: Menguji presentasi Kelompok %d pada kelas %s (%s - %s)",
                    nomorKelompok(presentasi.getKelompok()),
                    kelasPresentasi.getMataKuliahBuka().getMatakuliah().getIdMatkul(),
                    presentasi.getJamMulai().format(TIME_FMT),
                    presentasi.getJamSelesai().format(TIME_FMT)
                ));
            }
        }
    }

    private void tambahKonflikMahasiswa(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        tambahKonflikKuliahMahasiswa(konflik, context, jamMulai, jamSelesai);
        tambahKonflikUjianMahasiswa(konflik, context, jamMulai, jamSelesai);
        tambahKonflikPresentasiMahasiswa(konflik, context, idKelompok, jamMulai, jamSelesai);
    }

    private void tambahKonflikKuliahMahasiswa(
        DaftarKonflik konflik,
        BatchConflictContext context,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        Map<Integer, List<PesertaKelas>> pesertaByKelasId = pesertaPerKelas(context.pesertaMahasiswa());
        for (Kuliah kuliah : context.kuliahMahasiswa()) {
            if (context.idKelas().equals(kuliah.getKelas().getIdKelas())
                || !isOverlapping(jamMulai, jamSelesai, kuliah.getJamMulai(), kuliah.getJamSelesai())) {
                continue;
            }
            String kodeMk = kuliah.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
            List<PesertaKelas> terdampak = pesertaByKelasId.getOrDefault(
                kuliah.getKelas().getIdKelas(), Collections.emptyList()
            );
            for (PesertaKelas peserta : terdampak) {
                konflik.tambah("MAHASISWA", "Bentrok Mahasiswa", String.format(
                    "Bentrok Mahasiswa: %s memiliki jadwal kuliah %s (%s - %s)",
                    namaMahasiswa(peserta.getMahasiswa()),
                    kodeMk,
                    kuliah.getJamMulai().format(TIME_FMT),
                    kuliah.getJamSelesai().format(TIME_FMT)
                ));
            }
        }
    }

    private void tambahKonflikUjianMahasiswa(
        DaftarKonflik konflik,
        BatchConflictContext context,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId = pesertaPerMatkulBuka(context.pesertaMahasiswa());
        for (Ujian ujian : context.ujianMahasiswa()) {
            if (!isOverlapping(jamMulai, jamSelesai, ujian.getJamMulai(), ujian.getJamSelesai())) {
                continue;
            }
            String kodeMk = ujian.getMataKuliahBuka().getMatakuliah().getIdMatkul();
            List<PesertaKelas> terdampak = pesertaByMatkulBukaId
                .getOrDefault(ujian.getMataKuliahBuka().getIdMatkulBuka(), Collections.emptyList());
            for (PesertaKelas peserta : terdampak) {
                konflik.tambah("MAHASISWA", "Bentrok Mahasiswa", String.format(
                    "Bentrok Mahasiswa: %s memiliki jadwal %s %s (%s - %s)",
                    namaMahasiswa(peserta.getMahasiswa()),
                    ujian.getJenisUjian(),
                    kodeMk,
                    ujian.getJamMulai().format(TIME_FMT),
                    ujian.getJamSelesai().format(TIME_FMT)
                ));
            }
        }
    }

    private void tambahKonflikPresentasiMahasiswa(
        DaftarKonflik konflik,
        BatchConflictContext context,
        Integer idKelompok,
        LocalTime jamMulai,
        LocalTime jamSelesai
    ) {
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll = anggotaPerKelompok(context.anggotaSemuaKelasMahasiswa());
        for (Presentasi presentasi : context.presentasiMahasiswa()) {
            if (presentasi.getKelompok() == null) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(presentasi.getKelompok().getIdKelompok())) {
                continue;
            }
            if (!isOverlapping(jamMulai, jamSelesai, presentasi.getJamMulai(), presentasi.getJamSelesai())) {
                continue;
            }
            String kodeMk = presentasi.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
            List<AnggotaKelompok> terdampak = anggotaByKelompokAll
                .getOrDefault(presentasi.getKelompok().getIdKelompok(), Collections.emptyList());
            for (AnggotaKelompok anggota : terdampak) {
                konflik.tambah("MAHASISWA", "Bentrok Mahasiswa", String.format(
                    "Bentrok Mahasiswa: %s memiliki jadwal presentasi pada mata kuliah %s (%s - %s)",
                    namaMahasiswa(anggota.getMahasiswa()),
                    kodeMk,
                    presentasi.getJamMulai().format(TIME_FMT),
                    presentasi.getJamSelesai().format(TIME_FMT)
                ));
            }
        }
    }

    /** Daftar konflik tanpa duplikat: kunci dimensi + deskripsi hanya tercatat sekali. */
    private static final class DaftarKonflik {
        private final List<KonflikDetailDTO> daftar = new ArrayList<>();
        private final Set<String> kunciSudahAda = new LinkedHashSet<>();

        void tambah(String dimensi, String ringkasan, String deskripsi) {
            if (kunciSudahAda.add(dimensi + "::" + deskripsi)) {
                daftar.add(new KonflikDetailDTO(dimensi, ringkasan, deskripsi));
            }
        }

        List<KonflikDetailDTO> daftar() {
            return daftar;
        }
    }

    private PresentasiTerjadwalDTO toPresentasiTerjadwalDTO(Presentasi presentasi, BatchConflictContext context) {
        Kelompok kelompok = presentasi.getKelompok();
        int nomor = nomorKelompok(kelompok);
        String topik = "Kelompok " + nomor;
        if (kelompok.getTopik() != null && !kelompok.getTopik().isBlank()) {
            topik = kelompok.getTopik().trim();
        }
        int durasi = computeDurationMinutes(presentasi.getJamMulai(), presentasi.getJamSelesai(), DURASI_DEFAULT_MENIT);
        List<AnggotaItemDTO> anggota = context.anggotaByKelompokId()
            .getOrDefault(kelompok.getIdKelompok(), Collections.emptyList());

        return new PresentasiTerjadwalDTO(
            presentasi.getIdPresentasi(),
            kelompok.getIdKelompok(),
            nomor,
            topik,
            presentasi.getTanggal().toString(),
            presentasi.getJamMulai().format(TIME_FMT),
            presentasi.getJamSelesai().format(TIME_FMT),
            presentasi.getRuangan(),
            durasi,
            presentasi.getCatatan(),
            kodeKelas(kelompok.getKelas()),
            namaMatkulKelas(kelompok.getKelas(), "Mata Kuliah"),
            anggota
        );
    }

    private static String kodeKelas(Kelas kelas) {
        if (kelas == null) {
            return null;
        }
        return kelas.getKodeKelas();
    }

    private static String namaMatkulKelas(Kelas kelas, String namaDefault) {
        if (kelas == null || kelas.getMataKuliahBuka() == null || kelas.getMataKuliahBuka().getMatakuliah() == null) {
            return namaDefault;
        }
        return kelas.getMataKuliahBuka().getMatakuliah().getNama();
    }

    private static String namaDosen(Dosen dosen) {
        if (dosen == null) {
            return "Dosen Pengampu";
        }
        return dosen.getNama();
    }

    private static String namaMahasiswa(Mahasiswa mahasiswa) {
        if (mahasiswa == null) {
            return "Mahasiswa";
        }
        return mahasiswa.getNama();
    }

    private static int nomorKelompok(Kelompok kelompok) {
        if (kelompok == null || kelompok.getNoKelompok() == null) {
            return 1;
        }
        return kelompok.getNoKelompok();
    }

    private static int kapasitas(Kelompok kelompok) {
        if (kelompok.getKapasitas() == null) {
            return KAPASITAS_DEFAULT;
        }
        return kelompok.getKapasitas();
    }

    private static boolean punyaDurasi(Kelompok kelompok) {
        return kelompok != null && kelompok.getDurasiPresentasi() != null && kelompok.getDurasiPresentasi() > 0;
    }

    private static int durasiAtauDefault(Integer durasiMenit) {
        if (durasiMenit != null && durasiMenit > 0) {
            return durasiMenit;
        }
        return DURASI_DEFAULT_MENIT;
    }

    /** Hari dalam seminggu (1 = Senin) sebagai Short, sesuai tipe kolom hari pada tabel kuliah. */
    private static Short nomorHari(int hariKe) {
        return Integer.valueOf(hariKe).shortValue();
    }

    private int resolveKelompokDurasi(Kelompok kelompok) {
        if (punyaDurasi(kelompok)) {
            return kelompok.getDurasiPresentasi();
        }
        return DURASI_DEFAULT_MENIT;
    }

    private Kelompok findKelompokById(List<Kelompok> daftarKelompok, Integer idKelompok) {
        if (daftarKelompok == null || idKelompok == null) {
            return null;
        }
        for (Kelompok kelompok : daftarKelompok) {
            if (idKelompok.equals(kelompok.getIdKelompok())) {
                return kelompok;
            }
        }
        return null;
    }

    private int computeDurationMinutes(LocalTime start, LocalTime end, int defaultMinutes) {
        if (start == null || end == null || !end.isAfter(start)) {
            return defaultMinutes;
        }
        return Math.toIntExact(Duration.between(start, end).toMinutes());
    }

    private LocalDate parseTanggalWajib(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Tanggal presentasi wajib diisi.");
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Format tanggal tidak valid. Gunakan yyyy-MM-dd.");
        }
    }

    private LocalTime parseJamWajib(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Jam mulai wajib diisi.");
        }
        try {
            return parseJam(raw.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Format jam tidak valid. Gunakan HH:mm.");
        }
    }

    private LocalTime parseJam(String trimmed) {
        if (trimmed.length() == 5) {
            return LocalTime.parse(trimmed, TIME_FMT);
        }
        return LocalTime.parse(trimmed);
    }

    private String ruanganWajib(String raw) {
        String ruangan = ruanganBermakna(raw);
        if (ruangan == null) {
            throw new IllegalArgumentException("Ruangan wajib dipilih.");
        }
        return ruangan;
    }

    /** Identitas dosen berasal dari token login; nilai dari request hanya dipakai bila tidak ada sesi login. */
    private String dosenPemanggil(String dosenIdDariRequest) {
        String dariToken = AuthenticatedUserHelper.resolveDosenNidn();
        if (dariToken != null && !dariToken.isBlank()) {
            return dariToken;
        }
        return dosenIdDariRequest;
    }

    private LocalTime parseTimeOrDefault(String rawTime, LocalTime fallback) {
        if (rawTime == null || rawTime.isBlank()) {
            return fallback;
        }
        try {
            return parseJam(rawTime.trim());
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }

    private String resolveSemesterKelas(Kelas kelas) {
        if (kelas == null || kelas.getMataKuliahBuka() == null || kelas.getMataKuliahBuka().getSemesterAkademik() == null) {
            return "";
        }
        return kelas.getMataKuliahBuka().getSemesterAkademik().trim();
    }

    private boolean isLatestSemester(String semester) {
        Optional<String> latest = kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(s -> !s.isEmpty());
        return latest.isEmpty() || latest.get().equals(semester);
    }

    private void ensureSemesterTerbaru(Kelas kelas) {
        String semester = resolveSemesterKelas(kelas);
        if (!semester.isEmpty() && !isLatestSemester(semester)) {
            throw DosenException.badRequest(
                "Semester lampau bersifat hanya-baca. Penjadwalan hanya dapat diubah pada semester terbaru."
            );
        }
    }

    private record RawCell(
        String status,
        String badgeText,
        String deskripsi,
        String daftarMahasiswaBentrok,
        String namaAgendaBentrok,
        Integer idPresentasiTerjadwal,
        List<String> intervalTerpakai
    ) {
    }

    private record WeeklyBatchContext(
        Set<String> dosenIds,
        List<Kuliah> kuliahKelasIni,
        List<Kuliah> kuliahDosenAllDays,
        List<PengawasUjian> pengawasDosenWeek,
        List<Presentasi> presentasiWeekAll,
        List<PesertaKelas> pesertaMahasiswa,
        List<Kuliah> kuliahMahasiswaAllDays,
        List<Ujian> ujianMahasiswaWeek,
        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa,
        Map<Integer, Presentasi> presentasiByKelompokId,
        Map<Integer, List<PesertaKelas>> pesertaByKelasId,
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId,
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll
    ) {
    }

    private record BatchConflictContext(
        Integer idKelas,
        Set<String> dosenIds,
        Map<Integer, Kelompok> kelompokById,
        Map<Integer, List<AnggotaItemDTO>> anggotaByKelompokId,
        List<Kuliah> kuliahDosen,
        List<PengawasUjian> pengawasDosen,
        List<Presentasi> presentasiTanggalAll,
        List<PesertaKelas> pesertaMahasiswa,
        List<Kuliah> kuliahMahasiswa,
        List<Ujian> ujianMahasiswa,
        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa,
        List<Presentasi> presentasiMahasiswa,
        List<Kuliah> kuliahRuangan,
        List<Ujian> ujianRuangan,
        List<Presentasi> presentasiRuangan,
        Map<Integer, Presentasi> presentasiByKelompokId
    ) {
    }
}
