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
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Kuliah;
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
        String terbaru;
        if (!daftarSemester.isEmpty()) {
            terbaru = daftarSemester.get(0).kode();
        } else {
            terbaru = kelasRepository.findLatestSemesterOverall()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .orElse(null);
        }

        String aktif;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            aktif = requestedSemester.trim();
        } else {
            aktif = terbaru;
        }

        boolean isTerbaru;
        if (terbaru == null) {
            isTerbaru = true;
        } else {
            isTerbaru = terbaru.equals(aktif);
        }

        return new SemesterPenjadwalanContextDTO(
            aktif,
            SemesterAkademikResolver.formatSemesterDropdownLabel(aktif),
            terbaru,
            isTerbaru,
            !isTerbaru,
            daftarSemester
        );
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

        Map<Integer, KelasPenjadwalanDTO> uniqueClasses = new LinkedHashMap<>();
        if (summary.mataKuliahAjar() != null) {
            for (MataKuliahAjarItemDTO item : summary.mataKuliahAjar()) {
                if (item.idKelas() == null) {
                    continue;
                }
                String ruangan = ruanganBermakna(item.ruangan());
                KelasPenjadwalanDTO existing = uniqueClasses.get(item.idKelas());
                // Ruangan diambil dari jadwal kuliah pertama yang punya ruangan; null bila belum ada jadwal kuliah.
                if (existing == null || (existing.ruanganDefault() == null && ruangan != null)) {
                    uniqueClasses.put(item.idKelas(), new KelasPenjadwalanDTO(
                        item.idKelas(),
                        item.idMatkul(),
                        item.namaMatkul(),
                        item.kodeKelas(),
                        item.sks(),
                        ruangan,
                        summary.namaDosen(),
                        summary.email()
                    ));
                }
            }
        }

        return new ArrayList<>(uniqueClasses.values());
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
        Map<String, RuanganOptionDTO> rooms = new LinkedHashMap<>();
        for (String r : kuliahRepository.findDistinctRuangan()) {
            addRuangan(rooms, r);
        }
        for (String r : ujianRepository.findDistinctRuangan()) {
            addRuangan(rooms, r);
        }
        for (String r : presentasiRepository.findDistinctRuangan()) {
            addRuangan(rooms, r);
        }

        List<RuanganOptionDTO> result = new ArrayList<>(rooms.values());
        result.sort(Comparator.comparing(RuanganOptionDTO::kodeRuangan, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private void addRuangan(Map<String, RuanganOptionDTO> map, String rawRoom) {
        String clean = ruanganBermakna(rawRoom);
        if (clean == null) {
            return;
        }
        map.putIfAbsent(clean.toLowerCase(), new RuanganOptionDTO(clean, clean, null));
    }

    @Transactional(readOnly = true)
    public List<KelompokPenjadwalanDTO> getKelompokByKelas(Integer idKelas) {
        if (idKelas == null) {
            return Collections.emptyList();
        }

        List<Kelompok> kelompokEntities = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        if (kelompokEntities.isEmpty()) {
            return Collections.emptyList();
        }

        List<AnggotaKelompok> allAnggota = anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas);
        Map<Integer, List<AnggotaItemDTO>> rawAnggotaByKelompok = new HashMap<>();
        for (AnggotaKelompok ak : allAnggota) {
            if (ak.getKelompok() != null && ak.getMahasiswa() != null) {
                rawAnggotaByKelompok
                    .computeIfAbsent(ak.getKelompok().getIdKelompok(), k -> new ArrayList<>())
                    .add(new AnggotaItemDTO(ak.getMahasiswa().getNpm(), ak.getMahasiswa().getNama()));
            }
        }

        List<Presentasi> allPresentasi = presentasiRepository.findByKelasIdWithDetails(idKelas);
        Map<Integer, Presentasi> presentasiByKelompok = new HashMap<>();
        for (Presentasi p : allPresentasi) {
            if (p.getKelompok() != null) {
                presentasiByKelompok.put(p.getKelompok().getIdKelompok(), p);
            }
        }

        List<KelompokPenjadwalanDTO> result = new ArrayList<>();
        for (Kelompok kel : kelompokEntities) {
            Integer idKel = kel.getIdKelompok();
            int nomor = kel.getNoKelompok() != null ? kel.getNoKelompok().intValue() : 1;
            int kapasitas = kel.getKapasitas() != null ? kel.getKapasitas().intValue() : 4;
            String topik = normalizeTopik(kel.getTopik(), nomor);

            List<AnggotaPenjadwalanDTO> anggota = toAnggotaPenjadwalanList(
                rawAnggotaByKelompok.getOrDefault(idKel, Collections.emptyList())
            );
            Presentasi pres = presentasiByKelompok.get(idKel);

            if (pres != null) {
                int durasi = (kel.getDurasiPresentasi() != null && kel.getDurasiPresentasi() > 0)
                    ? kel.getDurasiPresentasi().intValue()
                    : computeDurationMinutes(pres.getJamMulai(), pres.getJamSelesai(), DURASI_DEFAULT_MENIT);
                result.add(new KelompokPenjadwalanDTO(
                    idKel,
                    nomor,
                    nomor,
                    topik,
                    kapasitas,
                    durasi,
                    true,
                    pres.getIdPresentasi(),
                    KalenderPekanHelper.namaHari(pres.getTanggal().getDayOfWeek().getValue()),
                    pres.getTanggal().toString(),
                    pres.getJamMulai().format(TIME_FMT),
                    pres.getJamSelesai().format(TIME_FMT),
                    pres.getRuangan(),
                    pres.getCatatan(),
                    anggota
                ));
            } else {
                result.add(new KelompokPenjadwalanDTO(
                    idKel,
                    nomor,
                    nomor,
                    topik,
                    kapasitas,
                    resolveKelompokDurasi(kel),
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    anggota
                ));
            }
        }

        return result;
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

    private List<AnggotaPenjadwalanDTO> toAnggotaPenjadwalanList(List<AnggotaItemDTO> items) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        List<AnggotaPenjadwalanDTO> list = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            AnggotaItemDTO m = items.get(i);
            list.add(new AnggotaPenjadwalanDTO(m.npm(), m.nama(), i == 0));
        }
        return list;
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
        Integer targetKelas = idKelas;
        Kelas kelas = kelasRepository.findByIdWithDetails(targetKelas)
            .orElseThrow(() -> DosenException.notFound("Kelas tidak ditemukan."));

        String semester = resolveSemesterKelas(kelas);
        boolean isSemesterTerbaru = isLatestSemester(semester);
        KalenderPekanHelper.RentangUjianSemester rentangUjian = semester.isEmpty()
            ? KalenderPekanHelper.RentangUjianSemester.KOSONG
            : KalenderPekanHelper.bangunRentangUjian(ujianRepository.findRentangTanggalUjianBySemester(semester));

        LocalDate earliestEvent = isSemesterTerbaru || semester.isEmpty()
            ? null
            : KalenderPekanHelper.earliestDate(
                rentangUjian.tanggalUjianTerawal().orElse(null),
                presentasiRepository.findEarliestTanggalBySemester(semester)
            );
        LocalDate defaultWeekMonday = KalenderPekanHelper.tentukanSeninPekan(
            null, isSemesterTerbaru, earliestEvent, LocalDate.now()
        );
        LocalDate monday = tanggalMulai != null
            ? KalenderPekanHelper.toMonday(tanggalMulai)
            : defaultWeekMonday;
        LocalDate friday = monday.plusDays(GRID_JUMLAH_HARI - 1);
        KalenderPekanHelper.InfoPekan infoPekan = rentangUjian.klasifikasiPekan(monday);
        String perkuliahanStartDate = rentangUjian.nearestPerkuliahanMonday(defaultWeekMonday).toString();

        List<HariMingguanDTO> hariList = KalenderPekanHelper.buatDaftarHari(monday);
        String rentangLabel = KalenderPekanHelper.formatRentangLabel(monday, friday);
        String prevMonday = monday.minusWeeks(1).toString();
        String nextMonday = monday.plusWeeks(1).toString();

        List<Kelompok> dbKelompokList = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(targetKelas);

        Kelompok selectedKelompok = null;
        if (!dbKelompokList.isEmpty()) {
            if (idKelompok != null) {
                for (Kelompok k : dbKelompokList) {
                    if (idKelompok.equals(k.getIdKelompok())) {
                        selectedKelompok = k;
                        break;
                    }
                }
            }
            if (selectedKelompok == null) {
                selectedKelompok = dbKelompokList.get(0);
            }
        }

        // Kelas tanpa kelompok: tidak ada kelompok aktif (null / 0), matriks tetap menampilkan jadwal dosen dan mahasiswa.
        Integer activeKelompokId = selectedKelompok != null ? selectedKelompok.getIdKelompok() : null;
        int activeNoKelompok = (selectedKelompok != null && selectedKelompok.getNoKelompok() != null)
            ? selectedKelompok.getNoKelompok().intValue()
            : 0;

        WeeklyBatchContext weeklyCtx = loadWeeklyBatchContext(
            targetKelas, kelas, semester, activeKelompokId, monday, friday, dosenId, infoPekan.isPekanUjian()
        );

        Presentasi existingKelompokPres = weeklyCtx.presentasiByKelompokId().get(activeKelompokId);
        int durasiMenit;
        if (requestedDurasiMenit != null && requestedDurasiMenit > 0) {
            durasiMenit = requestedDurasiMenit;
        } else if (selectedKelompok != null && selectedKelompok.getDurasiPresentasi() != null && selectedKelompok.getDurasiPresentasi() > 0) {
            durasiMenit = selectedKelompok.getDurasiPresentasi().intValue();
        } else if (existingKelompokPres != null) {
            durasiMenit = computeDurationMinutes(existingKelompokPres.getJamMulai(), existingKelompokPres.getJamSelesai(), DURASI_DEFAULT_MENIT);
        } else {
            durasiMenit = DURASI_DEFAULT_MENIT;
        }

        String idMatkul = kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul();
        String namaMatkul = resolveCourseName(kelas.getMataKuliahBuka().getMatakuliah());
        String kodeKelas = kelas.getKodeKelas();
        String namaKelasFull = idMatkul + " - " + namaMatkul + " (Kelas " + kodeKelas + ")";
        String ruanganDefault = resolveDefaultRuanganKelas(weeklyCtx.kuliahKelasIni());

        RawCell[][] grid = new RawCell[GRID_JUMLAH_JAM_MINGGUAN][GRID_JUMLAH_HARI];
        for (int dIdx = 0; dIdx < GRID_JUMLAH_HARI; dIdx++) {
            HariMingguanDTO hariDto = hariList.get(dIdx);
            LocalDate date = LocalDate.parse(hariDto.tanggal());
            short hariKe = (short) hariDto.hariKe();

            for (int hIdx = 0; hIdx < GRID_JUMLAH_JAM_MINGGUAN; hIdx++) {
                int hour = GRID_JAM_MULAI + hIdx;
                LocalTime slotStart = LocalTime.of(hour, 0);
                LocalTime slotEnd = LocalTime.of(hour + 1, 0);
                grid[hIdx][dIdx] = evaluateWeeklyCellState(
                    weeklyCtx,
                    targetKelas,
                    kelas,
                    activeKelompokId,
                    durasiMenit,
                    namaMatkul,
                    infoPekan.isPekanUjian(),
                    hariKe,
                    date,
                    slotStart,
                    slotEnd
                );
            }
        }

        List<BarisMatriksMingguanDTO> barisList = buildMergedRowsWithRowSpan(grid, hariList);

        return new MatriksMingguanResponseDTO(
            targetKelas,
            namaKelasFull,
            idMatkul,
            namaMatkul,
            ruanganDefault,
            activeKelompokId,
            activeNoKelompok,
            durasiMenit,
            semester,
            SemesterAkademikResolver.formatSemesterDropdownLabel(semester),
            isSemesterTerbaru,
            !isSemesterTerbaru,
            infoPekan.jenisPekan(),
            infoPekan.labelPekan(),
            perkuliahanStartDate,
            rentangUjian.utsStartDateStr(),
            rentangUjian.uasStartDateStr(),
            monday.toString(),
            friday.toString(),
            rentangLabel,
            prevMonday,
            nextMonday,
            hariList,
            barisList
        );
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
        Set<String> dosenIds = new LinkedHashSet<>();
        if (requestedDosenId != null && !requestedDosenId.isBlank()) {
            dosenIds.add(requestedDosenId.trim());
        }
        if (kelas != null) {
            if (kelas.getPenanggungJawab() != null && kelas.getPenanggungJawab().getNomorIndukDosen() != null) {
                dosenIds.add(kelas.getPenanggungJawab().getNomorIndukDosen());
            }
            if (kelas.getMataKuliahBuka() != null
                && kelas.getMataKuliahBuka().getKoordinator() != null
                && kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen() != null) {
                dosenIds.add(kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen());
            }
        }

        List<Kuliah> kuliahKelasIni = kuliahRepository.findByKelas_IdKelas(idKelas);
        for (Kuliah kul : kuliahKelasIni) {
            if (kul.getDosenPengajar() != null && kul.getDosenPengajar().getNomorIndukDosen() != null) {
                dosenIds.add(kul.getDosenPengajar().getNomorIndukDosen());
            }
        }

        // Pada pekan ujian (UTS/UAS), kuliah rutin tidak dimuat agar tidak menimbulkan bentrok palsu.
        List<Kuliah> kuliahDosenAllDays = (!isPekanUjian && !dosenIds.isEmpty())
            ? kuliahRepository.findByDosenIdsAndSemesterWithDetails(dosenIds, semester)
            : Collections.emptyList();
        List<PengawasUjian> pengawasDosenWeek = (isPekanUjian && !dosenIds.isEmpty())
            ? pengawasUjianRepository.findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(semester, monday, friday, dosenIds)
            : Collections.emptyList();
        List<Presentasi> presentasiWeekAll = presentasiRepository.findBySemesterAndTanggalBetweenWithDetails(
            semester, monday, friday
        );

        List<AnggotaKelompok> anggotaKelas = anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas);
        Set<String> groupNpms = new LinkedHashSet<>();
        for (AnggotaKelompok ak : anggotaKelas) {
            if (ak.getKelompok() != null && ak.getMahasiswa() != null) {
                if (idKelompok == null || idKelompok.equals(ak.getKelompok().getIdKelompok())) {
                    groupNpms.add(ak.getMahasiswa().getNpm());
                }
            }
        }

        List<PesertaKelas> pesertaMahasiswa = groupNpms.isEmpty()
            ? Collections.emptyList()
            : pesertaKelasRepository.findByNpmInAndSemesterWithDetails(groupNpms, semester);

        Set<Integer> studentKelasIds = new LinkedHashSet<>();
        Set<Integer> studentMatkulBukaIds = new LinkedHashSet<>();
        if (kelas != null && kelas.getMataKuliahBuka() != null) {
            studentMatkulBukaIds.add(kelas.getMataKuliahBuka().getIdMatkulBuka());
        }
        for (PesertaKelas pk : pesertaMahasiswa) {
            if (pk.getKelas() != null) {
                studentKelasIds.add(pk.getKelas().getIdKelas());
                if (pk.getKelas().getMataKuliahBuka() != null) {
                    studentMatkulBukaIds.add(pk.getKelas().getMataKuliahBuka().getIdMatkulBuka());
                }
            }
        }

        List<Kuliah> kuliahMahasiswaAllDays = (!isPekanUjian && !studentKelasIds.isEmpty())
            ? kuliahRepository.findByKelasIdsAndSemesterWithDetails(studentKelasIds, semester)
            : Collections.emptyList();

        List<Ujian> ujianMahasiswaWeek = (isPekanUjian && !studentMatkulBukaIds.isEmpty())
            ? ujianRepository.findBySemesterAndTanggalBetweenAndMatkulBukaIds(semester, monday, friday, studentMatkulBukaIds)
            : Collections.emptyList();

        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa = groupNpms.isEmpty()
            ? Collections.emptyList()
            : anggotaKelompokRepository.findByMahasiswaNpmInWithDetails(groupNpms);

        List<Presentasi> presentasiKelasIni = presentasiRepository.findByKelasIdWithDetails(idKelas);
        Map<Integer, Presentasi> presentasiByKelompokId = new HashMap<>();
        for (Presentasi p : presentasiKelasIni) {
            if (p.getKelompok() != null) {
                presentasiByKelompokId.put(p.getKelompok().getIdKelompok(), p);
            }
        }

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
            presentasiByKelompokId
        );
    }

    private RawCell evaluateWeeklyCellState(
        WeeklyBatchContext ctx,
        Integer idKelas,
        Kelas kelas,
        Integer idKelompok,
        int durasiMenit,
        String namaMatkulKelas,
        boolean isPekanUjian,
        short hariKe,
        LocalDate date,
        LocalTime slotStart,
        LocalTime slotEnd
    ) {
        Integer classMatkulBukaId = (kelas != null && kelas.getMataKuliahBuka() != null)
            ? kelas.getMataKuliahBuka().getIdMatkulBuka()
            : null;

        Map<Integer, List<PesertaKelas>> pesertaByKelasId = new HashMap<>();
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId = new HashMap<>();
        for (PesertaKelas pk : ctx.pesertaMahasiswa()) {
            if (pk.getKelas() != null) {
                pesertaByKelasId.computeIfAbsent(pk.getKelas().getIdKelas(), k -> new ArrayList<>()).add(pk);
                if (pk.getKelas().getMataKuliahBuka() != null) {
                    pesertaByMatkulBukaId
                        .computeIfAbsent(pk.getKelas().getMataKuliahBuka().getIdMatkulBuka(), k -> new ArrayList<>())
                        .add(pk);
                }
            }
        }

        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll = new HashMap<>();
        for (AnggotaKelompok ak : ctx.anggotaSemuaKelasMahasiswa()) {
            if (ak.getKelompok() != null) {
                anggotaByKelompokAll
                    .computeIfAbsent(ak.getKelompok().getIdKelompok(), k -> new ArrayList<>())
                    .add(ak);
            }
        }

        List<String> bookedIntervals = new ArrayList<>();
        Presentasi ownPresentation = null;
        List<Presentasi> otherPresentations = new ArrayList<>();

        for (Presentasi p : ctx.presentasiWeekAll()) {
            if (p.getKelompok() == null || !date.equals(p.getTanggal())) {
                continue;
            }
            if (!isOverlapping(slotStart, slotEnd, p.getJamMulai(), p.getJamSelesai())) {
                continue;
            }
            String pRange = formatBookedRangeKey(p.getJamMulai(), p.getJamSelesai());
            if (!bookedIntervals.contains(pRange)) {
                bookedIntervals.add(pRange);
            }

            if (idKelompok != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                ownPresentation = p;
            } else if (isSameLecturerForPresentation(p, idKelas, ctx.dosenIds())) {
                otherPresentations.add(p);
            }
        }

        if (ownPresentation != null) {
            int noKel = ownPresentation.getKelompok().getNoKelompok() != null
                ? ownPresentation.getKelompok().getNoKelompok().intValue()
                : 1;
            String timeDotRange = ownPresentation.getJamMulai().format(DOT_TIME_FMT)
                + " - " + ownPresentation.getJamSelesai().format(DOT_TIME_FMT);
            String matkulName = resolveNamaMatkul(ownPresentation, kelas);
            return new RawCell(
                "TERJADWAL",
                "Terjadwal",
                "Kelompok " + noKel + "\n" + matkulName + "\n" + timeDotRange,
                "",
                "",
                ownPresentation.getIdPresentasi(),
                bookedIntervals
            );
        }

        if (!otherPresentations.isEmpty()) {
            List<LocalTime[]> freeSubSlots = findFreeSubSlotsForHour(
                ctx, idKelas, classMatkulBukaId, idKelompok, isPekanUjian, hariKe, date,
                slotStart, slotEnd, durasiMenit,
                pesertaByKelasId, pesertaByMatkulBukaId, anggotaByKelompokAll, bookedIntervals
            );
            List<OccupiedPresentationItem> occupiedItems = toOccupiedItems(otherPresentations, kelas);

            if (!freeSubSlots.isEmpty()) {
                return buildPartialAvailableRawCell(occupiedItems, freeSubSlots, bookedIntervals);
            }
            return buildAggregatedPresentationConflictCell(occupiedItems, bookedIntervals);
        }

        if (!isPekanUjian) {
            for (Kuliah kul : ctx.kuliahDosenAllDays()) {
                if (kul.getHari() != null && kul.getHari() == hariKe
                    && !idKelas.equals(kul.getKelas().getIdKelas())
                    && isOverlapping(slotStart, slotEnd, kul.getJamMulai(), kul.getJamSelesai())) {
                    String namaMk = resolveCourseName(kul.getKelas().getMataKuliahBuka().getMatakuliah());
                    String kodeKls = kul.getKelas().getKodeKelas();
                    String deskripsi = (kodeKls != null && !kodeKls.isBlank())
                        ? "Mengajar " + namaMk + " (Kelas " + kodeKls.trim() + ")"
                        : "Mengajar " + namaMk;
                    return new RawCell("BENTROK_DOSEN", "Dosen Sibuk", deskripsi, "", "", null, bookedIntervals);
                }
            }
        } else {
            for (PengawasUjian pu : ctx.pengawasDosenWeek()) {
                Ujian u = pu.getUjian();
                if (u != null
                    && date.equals(u.getTanggal())
                    && (classMatkulBukaId == null || !classMatkulBukaId.equals(u.getMataKuliahBuka().getIdMatkulBuka()))
                    && isOverlapping(slotStart, slotEnd, u.getJamMulai(), u.getJamSelesai())) {
                    String namaMk = resolveCourseName(u.getMataKuliahBuka().getMatakuliah());
                    return new RawCell("BENTROK_DOSEN", "Dosen Sibuk", "Mengawas Ujian " + namaMk, "", "", null, bookedIntervals);
                }
            }
        }

        if (!isPekanUjian) {
            for (Kuliah kul : ctx.kuliahMahasiswaAllDays()) {
                if (kul.getHari() != null && kul.getHari() == hariKe
                    && !idKelas.equals(kul.getKelas().getIdKelas())
                    && isOverlapping(slotStart, slotEnd, kul.getJamMulai(), kul.getJamSelesai())) {
                    List<PesertaKelas> students = pesertaByKelasId.getOrDefault(kul.getKelas().getIdKelas(), Collections.emptyList());
                    if (!students.isEmpty()) {
                        String names = joinStudentFirstNames(students);
                        String namaMk = resolveCourseName(kul.getKelas().getMataKuliahBuka().getMatakuliah());
                        String agenda = "Kuliah " + namaMk;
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
                }
            }
        } else {
            for (Ujian u : ctx.ujianMahasiswaWeek()) {
                Integer mkbId = u.getMataKuliahBuka().getIdMatkulBuka();
                if (date.equals(u.getTanggal())
                    && (classMatkulBukaId == null || !classMatkulBukaId.equals(mkbId))
                    && isOverlapping(slotStart, slotEnd, u.getJamMulai(), u.getJamSelesai())) {
                    List<PesertaKelas> students = pesertaByMatkulBukaId.getOrDefault(mkbId, Collections.emptyList());
                    if (!students.isEmpty()) {
                        String names = joinStudentFirstNames(students);
                        String namaMk = resolveCourseName(u.getMataKuliahBuka().getMatakuliah());
                        String agenda = "Ujian " + u.getJenisUjian().toUpperCase() + " " + namaMk;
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
                }
            }
        }

        for (Presentasi p : ctx.presentasiWeekAll()) {
            if (p.getKelompok() == null || !date.equals(p.getTanggal())) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                continue;
            }
            List<AnggotaKelompok> affected = anggotaByKelompokAll.getOrDefault(
                p.getKelompok().getIdKelompok(), Collections.emptyList()
            );
            if (!affected.isEmpty() && isOverlapping(slotStart, slotEnd, p.getJamMulai(), p.getJamSelesai())) {
                Set<String> firstNames = new LinkedHashSet<>();
                for (AnggotaKelompok ak : affected) {
                    if (ak.getMahasiswa() != null && ak.getMahasiswa().getNama() != null) {
                        firstNames.add(extractFirstName(ak.getMahasiswa().getNama()));
                    }
                }
                String names = String.join(", ", firstNames);
                String namaMk = resolveCourseName(
                    p.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah()
                );
                String agenda = "Presentasi " + namaMk;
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
        }

        if (!isPekanUjian) {
            for (Kuliah kul : ctx.kuliahKelasIni()) {
                if (kul.getHari() != null && kul.getHari() == hariKe
                    && isOverlapping(slotStart, slotEnd, kul.getJamMulai(), kul.getJamSelesai())) {
                    return new RawCell(
                        "PRIORITAS_KELAS",
                        "Jam Reguler " + namaMatkulKelas,
                        "Aman, Semua Bisa Hadir",
                        "",
                        "",
                        null,
                        bookedIntervals
                    );
                }
            }
        } else if (classMatkulBukaId != null) {
            for (Ujian u : ctx.ujianMahasiswaWeek()) {
                if (date.equals(u.getTanggal())
                    && classMatkulBukaId.equals(u.getMataKuliahBuka().getIdMatkulBuka())
                    && isOverlapping(slotStart, slotEnd, u.getJamMulai(), u.getJamSelesai())) {
                    return new RawCell(
                        "PRIORITAS_KELAS",
                        "Jadwal Ujian " + namaMatkulKelas,
                        "Aman, Semua Bisa Hadir",
                        "",
                        "",
                        null,
                        bookedIntervals
                    );
                }
            }
        }

        return new RawCell("KOSONG", "Kosong", "", "", "", null, bookedIntervals);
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
        for (Presentasi p : presentations) {
            int noKel = (p.getKelompok() != null && p.getKelompok().getNoKelompok() != null)
                ? p.getKelompok().getNoKelompok().intValue()
                : 1;
            items.add(new OccupiedPresentationItem(
                p.getIdPresentasi(),
                "Kelompok " + noKel,
                resolveNamaMatkul(p, fallbackKelas),
                p.getJamMulai(),
                p.getJamSelesai()
            ));
        }
        return items;
    }

    private RawCell buildAggregatedPresentationConflictCell(
        List<OccupiedPresentationItem> items,
        List<String> bookedIntervals
    ) {
        List<OccupiedPresentationItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(OccupiedPresentationItem::startTime)
            .thenComparing(OccupiedPresentationItem::endTime));

        String groupsLabel = formatAggregatedGroupNames(sorted);
        String coursesLabel = formatAggregatedCourseNames(sorted);
        String timeRangeLabel = mergeDotIntervals(sorted);
        Integer firstId = sorted.isEmpty() ? null : sorted.get(0).idPresentasi();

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
        List<OccupiedPresentationItem> sorted = new ArrayList<>(occupiedItems);
        sorted.sort(Comparator.comparing(OccupiedPresentationItem::startTime)
            .thenComparing(OccupiedPresentationItem::endTime));

        List<String> freeDotStrings = new ArrayList<>();
        for (LocalTime[] free : freeSubSlots) {
            freeDotStrings.add(free[0].format(DOT_TIME_FMT) + " - " + free[1].format(DOT_TIME_FMT));
        }
        String primaryLabel = "Kosong (" + String.join(", ", freeDotStrings) + ")";
        String groupsLabel = formatAggregatedGroupNames(sorted);
        String timeRangeLabel = mergeDotIntervals(sorted);
        String secondaryInfo = "Terisi: " + groupsLabel + " \u00b7 " + timeRangeLabel;

        return new RawCell(
            "TERSEDIA_SEBAGIAN",
            primaryLabel,
            secondaryInfo,
            "",
            "",
            null,
            bookedIntervals
        );
    }

    private String formatAggregatedGroupNames(List<OccupiedPresentationItem> sorted) {
        Set<String> uniqueGroups = new LinkedHashSet<>();
        for (OccupiedPresentationItem item : sorted) {
            if (item.groupName() != null && !item.groupName().isBlank()) {
                uniqueGroups.add(item.groupName());
            }
        }
        List<String> list = new ArrayList<>(uniqueGroups);
        int n = list.size();
        if (n == 0) return "Kelompok";
        if (n == 1) return list.get(0);
        if (n == 2) return list.get(0) + " & " + list.get(1);
        return String.join(", ", list.subList(0, n - 1)) + " & " + list.get(n - 1);
    }

    private String formatAggregatedCourseNames(List<OccupiedPresentationItem> sorted) {
        Set<String> uniqueCourses = new LinkedHashSet<>();
        for (OccupiedPresentationItem item : sorted) {
            if (item.courseName() != null && !item.courseName().isBlank()) {
                uniqueCourses.add(item.courseName());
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
            if (!nextStart.isAfter(curEnd)) {
                if (nextEnd.isAfter(curEnd)) {
                    curEnd = nextEnd;
                }
            } else {
                merged.add(new LocalTime[]{curStart, curEnd});
                curStart = nextStart;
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

    private boolean isSameLecturerForPresentation(Presentasi p, Integer idKelas, Set<String> dosenIds) {
        if (p == null || p.getKelompok() == null || p.getKelompok().getKelas() == null) {
            return false;
        }
        Kelas pKelas = p.getKelompok().getKelas();
        if (idKelas != null && idKelas.equals(pKelas.getIdKelas())) {
            return true;
        }
        if (pKelas.getPenanggungJawab() != null
            && dosenIds.contains(pKelas.getPenanggungJawab().getNomorIndukDosen())) {
            return true;
        }
        return pKelas.getMataKuliahBuka() != null
            && pKelas.getMataKuliahBuka().getKoordinator() != null
            && dosenIds.contains(pKelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen());
    }

    private List<LocalTime[]> findFreeSubSlotsForHour(
        WeeklyBatchContext ctx,
        Integer idKelas,
        Integer classMatkulBukaId,
        Integer idKelompok,
        boolean isPekanUjian,
        short hariKe,
        LocalDate date,
        LocalTime slotStart,
        LocalTime slotEnd,
        int durasiMenit,
        Map<Integer, List<PesertaKelas>> pesertaByKelasId,
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId,
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll,
        List<String> bookedIntervals
    ) {
        List<LocalTime[]> freeSlots = new ArrayList<>();
        int effectiveDurasi = durasiMenit > 0 ? durasiMenit : DURASI_DEFAULT_MENIT;
        int stepMinutes = (effectiveDurasi >= 30) ? 30 : effectiveDurasi;

        LocalTime cursor = slotStart;
        while (!cursor.plusMinutes(effectiveDurasi).isAfter(slotEnd)) {
            LocalTime subStart = cursor;
            LocalTime subEnd = cursor.plusMinutes(effectiveDurasi);
            if (hasSubSlotConflict(
                ctx, idKelas, classMatkulBukaId, idKelompok, isPekanUjian, hariKe, date,
                subStart, subEnd, pesertaByKelasId, pesertaByMatkulBukaId, anggotaByKelompokAll
            )) {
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

    private boolean hasSubSlotConflict(
        WeeklyBatchContext ctx,
        Integer idKelas,
        Integer classMatkulBukaId,
        Integer idKelompok,
        boolean isPekanUjian,
        short hariKe,
        LocalDate date,
        LocalTime subStart,
        LocalTime subEnd,
        Map<Integer, List<PesertaKelas>> pesertaByKelasId,
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId,
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll
    ) {
        for (Presentasi p : ctx.presentasiWeekAll()) {
            if (p.getKelompok() == null || !date.equals(p.getTanggal())) {
                continue;
            }
            if (!isOverlapping(subStart, subEnd, p.getJamMulai(), p.getJamSelesai())) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                continue;
            }
            if (isSameLecturerForPresentation(p, idKelas, ctx.dosenIds())) {
                return true;
            }
            if (!anggotaByKelompokAll.getOrDefault(p.getKelompok().getIdKelompok(), Collections.emptyList()).isEmpty()) {
                return true;
            }
        }

        if (!isPekanUjian) {
            for (Kuliah kul : ctx.kuliahDosenAllDays()) {
                if (kul.getHari() != null && kul.getHari() == hariKe
                    && !idKelas.equals(kul.getKelas().getIdKelas())
                    && isOverlapping(subStart, subEnd, kul.getJamMulai(), kul.getJamSelesai())) {
                    return true;
                }
            }
            for (Kuliah kul : ctx.kuliahMahasiswaAllDays()) {
                if (kul.getHari() != null && kul.getHari() == hariKe
                    && !idKelas.equals(kul.getKelas().getIdKelas())
                    && isOverlapping(subStart, subEnd, kul.getJamMulai(), kul.getJamSelesai())
                    && !pesertaByKelasId.getOrDefault(kul.getKelas().getIdKelas(), Collections.emptyList()).isEmpty()) {
                    return true;
                }
            }
        } else {
            for (PengawasUjian pu : ctx.pengawasDosenWeek()) {
                Ujian u = pu.getUjian();
                if (u != null && date.equals(u.getTanggal())
                    && (classMatkulBukaId == null || !classMatkulBukaId.equals(u.getMataKuliahBuka().getIdMatkulBuka()))
                    && isOverlapping(subStart, subEnd, u.getJamMulai(), u.getJamSelesai())) {
                    return true;
                }
            }
            for (Ujian u : ctx.ujianMahasiswaWeek()) {
                Integer mkbId = u.getMataKuliahBuka().getIdMatkulBuka();
                if (date.equals(u.getTanggal())
                    && (classMatkulBukaId == null || !classMatkulBukaId.equals(mkbId))
                    && isOverlapping(subStart, subEnd, u.getJamMulai(), u.getJamSelesai())
                    && !pesertaByMatkulBukaId.getOrDefault(mkbId, Collections.emptyList()).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<BarisMatriksMingguanDTO> buildMergedRowsWithRowSpan(
        RawCell[][] grid,
        List<HariMingguanDTO> hariList
    ) {
        int numHours = GRID_JUMLAH_JAM_MINGGUAN;
        int numDays = GRID_JUMLAH_HARI;
        int[][] rowSpans = new int[numHours][numDays];
        boolean[][] skip = new boolean[numHours][numDays];
        LocalTime[][] blockEnd = new LocalTime[numHours][numDays];

        for (int d = 0; d < numDays; d++) {
            int h = 0;
            while (h < numHours) {
                RawCell current = grid[h][d];
                int span = 1;
                if (!"KOSONG".equals(current.status())) {
                    while (h + span < numHours && isSameMergeableBlock(current, grid[h + span][d])) {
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

        List<BarisMatriksMingguanDTO> rows = new ArrayList<>(numHours);
        for (int h = 0; h < numHours; h++) {
            LocalTime rowStart = LocalTime.of(GRID_JAM_MULAI + h, 0);
            LocalTime rowEnd = LocalTime.of(GRID_JAM_MULAI + h + 1, 0);
            String rowStartStr = rowStart.format(TIME_FMT);
            String rowEndStr = rowEnd.format(TIME_FMT);
            String labelWaktu = rowStartStr + " - " + rowEndStr;

            List<SelMatriksMingguanDTO> cells = new ArrayList<>(numDays);
            for (int d = 0; d < numDays; d++) {
                HariMingguanDTO hari = hariList.get(d);
                RawCell rc = grid[h][d];
                List<String> intervals = rc.intervalTerpakai() != null ? rc.intervalTerpakai() : Collections.emptyList();
                if (skip[h][d]) {
                    cells.add(new SelMatriksMingguanDTO(
                        hari.hariKe(),
                        hari.namaHari(),
                        hari.tanggal(),
                        hari.labelLengkap(),
                        rowStartStr,
                        rowEndStr,
                        labelWaktu,
                        rc.status(),
                        rc.badgeText(),
                        rc.deskripsi(),
                        rc.daftarMahasiswaBentrok(),
                        rc.namaAgendaBentrok(),
                        0,
                        true,
                        rc.idPresentasiTerjadwal(),
                        intervals
                    ));
                } else {
                    LocalTime effectiveEnd = blockEnd[h][d] != null ? blockEnd[h][d] : rowEnd;
                    String effectiveEndStr = effectiveEnd.format(TIME_FMT);
                    String blockRangeLabel = rowStartStr + " - " + effectiveEndStr;
                    cells.add(new SelMatriksMingguanDTO(
                        hari.hariKe(),
                        hari.namaHari(),
                        hari.tanggal(),
                        hari.labelLengkap(),
                        rowStartStr,
                        effectiveEndStr,
                        blockRangeLabel,
                        rc.status(),
                        rc.badgeText(),
                        rc.deskripsi(),
                        rc.daftarMahasiswaBentrok(),
                        rc.namaAgendaBentrok(),
                        rowSpans[h][d],
                        false,
                        rc.idPresentasiTerjadwal(),
                        intervals
                    ));
                }
            }

            rows.add(new BarisMatriksMingguanDTO(rowStartStr, rowEndStr, labelWaktu, cells));
        }
        return rows;
    }

    private boolean isSameMergeableBlock(RawCell a, RawCell b) {
        if (a == null || b == null) return false;
        return Objects.equals(a.status(), b.status())
            && Objects.equals(a.badgeText(), b.badgeText())
            && Objects.equals(a.deskripsi(), b.deskripsi());
    }

    private String joinStudentFirstNames(List<PesertaKelas> pesertaList) {
        Set<String> names = new LinkedHashSet<>();
        for (PesertaKelas pk : pesertaList) {
            if (pk.getMahasiswa() != null && pk.getMahasiswa().getNama() != null) {
                names.add(extractFirstName(pk.getMahasiswa().getNama()));
            }
        }
        return String.join(", ", names);
    }

    private String extractFirstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "Mahasiswa";
        String trimmed = fullName.trim();
        int spaceIdx = trimmed.indexOf(' ');
        return spaceIdx > 0 ? trimmed.substring(0, spaceIdx) : trimmed;
    }

    private String resolveNamaMatkul(Presentasi p, Kelas fallbackKelas) {
        Kelas k = (p != null && p.getKelompok() != null && p.getKelompok().getKelas() != null)
            ? p.getKelompok().getKelas()
            : fallbackKelas;
        if (k != null && k.getMataKuliahBuka() != null && k.getMataKuliahBuka().getMatakuliah() != null) {
            String nama = k.getMataKuliahBuka().getMatakuliah().getNama();
            if (nama != null && !nama.isBlank()) {
                return nama;
            }
        }
        return "Mata Kuliah";
    }

    private String resolveCourseName(MataKuliah mk) {
        if (mk != null && mk.getNama() != null && !mk.getNama().isBlank()) {
            return mk.getNama().trim();
        }
        return "Mata Kuliah";
    }

    private String resolveDefaultRuanganKelas(List<Kuliah> kuliahList) {
        if (kuliahList != null) {
            for (Kuliah k : kuliahList) {
                String ruangan = ruanganBermakna(k.getRuangan());
                if (ruangan != null) {
                    return ruangan;
                }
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
        Integer targetKelas = idKelas;
        String targetRuangan = ruanganWajib(ruangan);
        LocalDate targetTanggal = tanggal != null ? tanggal : LocalDate.now();

        Kelas kelas = kelasRepository.findByIdWithDetails(targetKelas)
            .orElseThrow(() -> DosenException.notFound("Kelas tidak ditemukan."));
        List<Kelompok> dbKelompok = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(targetKelas);

        BatchConflictContext context = loadBatchConflictContext(
            targetKelas,
            kelas,
            dbKelompok,
            idKelompokFilter,
            targetRuangan,
            targetTanggal,
            dosenId
        );

        String namaKelas = kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul() + " - "
            + kelas.getMataKuliahBuka().getMatakuliah().getNama() + " (Kelas " + kelas.getKodeKelas() + ")";

        List<SlotMatriksDTO> slots = new ArrayList<>();
        for (int hour = GRID_JAM_MULAI; hour < GRID_JAM_AKHIR_HARIAN; hour++) {
            LocalTime slotStart = LocalTime.of(hour, 0);
            LocalTime slotEnd = LocalTime.of(hour + 1, 0);
            String startStr = slotStart.format(TIME_FMT);
            String endStr = slotEnd.format(TIME_FMT);
            String label = startStr + " - " + endStr;

            Presentasi matchingPresentasi = findClassPresentasiInSlot(context, targetKelas, targetRuangan, slotStart, slotEnd);
            if (matchingPresentasi != null) {
                PresentasiTerjadwalDTO presDto = toPresentasiTerjadwalDTO(matchingPresentasi, context);
                slots.add(new SlotMatriksDTO(
                    startStr,
                    endStr,
                    label,
                    "TERISI",
                    null,
                    Collections.emptyList(),
                    presDto
                ));
                continue;
            }

            List<KonflikDetailDTO> conflicts = evaluateSlotConflicts(
                context,
                idKelompokFilter,
                targetRuangan,
                slotStart,
                slotEnd,
                false
            );

            if (!conflicts.isEmpty()) {
                slots.add(new SlotMatriksDTO(
                    startStr,
                    endStr,
                    label,
                    "BENTROK",
                    conflicts.get(0).deskripsi(),
                    conflicts,
                    null
                ));
            } else {
                slots.add(new SlotMatriksDTO(
                    startStr,
                    endStr,
                    label,
                    "TERSEDIA",
                    null,
                    Collections.emptyList(),
                    null
                ));
            }
        }

        return new MatriksPenjadwalanResponseDTO(
            targetKelas,
            namaKelas,
            targetRuangan,
            targetTanggal.toString(),
            KalenderPekanHelper.namaHari(targetTanggal.getDayOfWeek().getValue()),
            slots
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
        int durasi = (selectedKelompok != null && selectedKelompok.getDurasiPresentasi() != null && selectedKelompok.getDurasiPresentasi() > 0)
            ? selectedKelompok.getDurasiPresentasi().intValue()
            : ((request.durasiMenit() != null && request.durasiMenit() > 0) ? request.durasiMenit() : DURASI_DEFAULT_MENIT);
        LocalTime jamSelesai = jamMulai.plusMinutes(durasi);

        BatchConflictContext context = loadBatchConflictContext(
            idKelas,
            kelas,
            dbKelompok,
            idKelompok,
            ruangan,
            tanggal,
            dosenPemanggil(request.dosenId())
        );

        List<KonflikDetailDTO> conflicts = evaluateSlotConflicts(
            context,
            idKelompok,
            ruangan,
            jamMulai,
            jamSelesai,
            true
        );

        return new CekBentrokResponseDTO(
            !conflicts.isEmpty(),
            jamMulai.format(TIME_FMT),
            jamSelesai.format(TIME_FMT),
            durasi,
            conflicts
        );
    }

    public PresentasiTerjadwalDTO simpanPresentasi(SimpanPresentasiRequestDTO request) {
        if (request == null || request.idKelompok() == null) {
            throw new IllegalArgumentException("Kelompok wajib dipilih sebelum menyimpan jadwal presentasi.");
        }

        Kelompok kelompok = kelompokRepository.findById(request.idKelompok())
            .orElseThrow(() -> DosenException.notFound("Kelompok tidak ditemukan."));

        Integer idKelasKelompok = kelompok.getKelas() != null ? kelompok.getKelas().getIdKelas() : null;
        Integer idKelas = request.idKelas() != null ? request.idKelas() : idKelasKelompok;
        if (idKelas == null) {
            throw new IllegalArgumentException("Kelas wajib dipilih sebelum menyimpan jadwal presentasi.");
        }
        if (idKelasKelompok != null && !idKelasKelompok.equals(idKelas)) {
            throw new IllegalArgumentException("Kelompok yang dipilih bukan bagian dari kelas ini.");
        }
        ensureSemesterTerbaru(kelompok.getKelas());

        String rawRoom = (request.ruangan() != null && !request.ruangan().isBlank())
            ? request.ruangan()
            : request.idRuangan();
        String ruangan = ruanganWajib(rawRoom);

        LocalDate tanggal = parseTanggalWajib(request.tanggal());
        LocalTime jamMulai = parseJamWajib(request.jamMulai());

        Kelompok targetKelompok = kelompok;
        int durasi;
        LocalTime jamSelesai;
        if (targetKelompok != null && targetKelompok.getDurasiPresentasi() != null && targetKelompok.getDurasiPresentasi() > 0) {
            durasi = targetKelompok.getDurasiPresentasi().intValue();
            jamSelesai = jamMulai.plusMinutes(durasi);
        } else {
            durasi = (request.durasiMenit() != null && request.durasiMenit() > 0) ? request.durasiMenit() : DURASI_DEFAULT_MENIT;
            jamSelesai = (request.jamSelesai() != null && !request.jamSelesai().isBlank())
                ? parseTimeOrDefault(request.jamSelesai(), jamMulai.plusMinutes(durasi))
                : jamMulai.plusMinutes(durasi);

            if (jamSelesai.isAfter(jamMulai)) {
                durasi = computeDurationMinutes(jamMulai, jamSelesai, durasi);
            } else {
                jamSelesai = jamMulai.plusMinutes(durasi);
            }
        }

        boolean forceOverride = Boolean.TRUE.equals(request.forceOverride());

        CekBentrokResponseDTO hasilCek = cekBentrok(new CekBentrokRequestDTO(
            idKelas,
            request.idKelompok(),
            ruangan,
            tanggal.toString(),
            jamMulai.format(TIME_FMT),
            durasi,
            request.dosenId()
        ));

        if (hasilCek.adaBentrok()) {
            // Even when forceOverride == true, never allow double-booking the exact same group (KELOMPOK)
            // or overriding a lecturer conflict (DOSEN). Partial student conflicts (MAHASISWA) can be overridden.
            List<KonflikDetailDTO> blockingConflicts = new ArrayList<>();
            for (KonflikDetailDTO k : hasilCek.konflikList()) {
                if (!forceOverride) {
                    blockingConflicts.add(k);
                } else if ("KELOMPOK".equals(k.dimensi()) || "DOSEN".equals(k.dimensi())) {
                    blockingConflicts.add(k);
                }
            }

            if (!blockingConflicts.isEmpty()) {
                String primaryReason = blockingConflicts.get(0).deskripsi();
                throw new ConflictScheduleException(
                    primaryReason,
                    new CekBentrokResponseDTO(
                        true,
                        jamMulai.format(TIME_FMT),
                        jamSelesai.format(TIME_FMT),
                        durasi,
                        blockingConflicts
                    )
                );
            }
        }

        Presentasi presentasi = new Presentasi();
        presentasi.setKelompok(kelompok);
        presentasi.setTanggal(tanggal);
        presentasi.setJamMulai(jamMulai);
        presentasi.setJamSelesai(jamSelesai);
        presentasi.setRuangan(ruangan);
        presentasi.setAdaBentrok(hasilCek.adaBentrok());
        presentasi.setCatatan(request.catatan() != null && !request.catatan().isBlank() ? request.catatan().trim() : null);

        Presentasi saved = presentasiRepository.save(presentasi);

        List<AnggotaKelompok> anggotaEntities = anggotaKelompokRepository.findByKelompok_IdKelompok(kelompok.getIdKelompok());
        List<AnggotaItemDTO> anggotaDtos = new ArrayList<>();
        for (AnggotaKelompok ak : anggotaEntities) {
            if (ak.getMahasiswa() != null) {
                anggotaDtos.add(new AnggotaItemDTO(ak.getMahasiswa().getNpm(), ak.getMahasiswa().getNama()));
            }
        }

        Kelas kls = kelompok.getKelas();
        String kodeKelas = kls != null ? kls.getKodeKelas() : null;
        String namaMatkul = (kls != null && kls.getMataKuliahBuka() != null && kls.getMataKuliahBuka().getMatakuliah() != null)
            ? kls.getMataKuliahBuka().getMatakuliah().getNama()
            : null;

        return new PresentasiTerjadwalDTO(
            saved.getIdPresentasi(),
            kelompok.getIdKelompok(),
            kelompok.getNoKelompok() != null ? kelompok.getNoKelompok().intValue() : 1,
            kelompok.getTopik() != null ? kelompok.getTopik() : ("Kelompok " + kelompok.getNoKelompok()),
            saved.getTanggal().toString(),
            saved.getJamMulai().format(TIME_FMT),
            saved.getJamSelesai().format(TIME_FMT),
            saved.getRuangan(),
            durasi,
            saved.getCatatan(),
            kodeKelas,
            namaMatkul,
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
        Presentasi pres = existing.get();
        if (pres.getKelompok() != null) {
            ensureSemesterTerbaru(pres.getKelompok().getKelas());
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
        short hari = (short) tanggal.getDayOfWeek().getValue();
        String semester = resolveSemesterKelas(kelas);
        boolean isPekanUjian = !semester.isEmpty()
            && KalenderPekanHelper.bangunRentangUjian(ujianRepository.findRentangTanggalUjianBySemester(semester))
                .klasifikasiPekan(tanggal)
                .isPekanUjian();

        Set<String> dosenIds = new LinkedHashSet<>();
        if (requestedDosenId != null && !requestedDosenId.isBlank()) {
            dosenIds.add(requestedDosenId.trim());
        }
        if (kelas != null) {
            if (kelas.getPenanggungJawab() != null && kelas.getPenanggungJawab().getNomorIndukDosen() != null) {
                dosenIds.add(kelas.getPenanggungJawab().getNomorIndukDosen());
            }
            if (kelas.getMataKuliahBuka() != null
                && kelas.getMataKuliahBuka().getKoordinator() != null
                && kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen() != null) {
                dosenIds.add(kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen());
            }
        }
        List<Kuliah> kuliahKelasIni = kuliahRepository.findByKelas_IdKelas(idKelas);
        for (Kuliah kul : kuliahKelasIni) {
            if (kul.getDosenPengajar() != null && kul.getDosenPengajar().getNomorIndukDosen() != null) {
                dosenIds.add(kul.getDosenPengajar().getNomorIndukDosen());
            }
        }

        List<Kuliah> kuliahDosen = (!isPekanUjian && !dosenIds.isEmpty())
            ? kuliahRepository.findByHariAndDosenIdsAndSemesterWithDetails(hari, dosenIds, semester)
            : Collections.emptyList();
        List<PengawasUjian> pengawasDosen = dosenIds.isEmpty()
            ? Collections.emptyList()
            : pengawasUjianRepository.findBySemesterAndTanggalAndDosenIdsWithDetails(semester, tanggal, dosenIds);
        List<Presentasi> presentasiTanggalAll = presentasiRepository.findBySemesterAndTanggalWithDetails(semester, tanggal);

        List<AnggotaKelompok> anggotaKelas = anggotaKelompokRepository.findByKelasIdWithMahasiswaAndKelompok(idKelas);
        Map<Integer, List<AnggotaItemDTO>> anggotaByKelompokId = new HashMap<>();
        Set<String> targetNpms = new LinkedHashSet<>();
        for (AnggotaKelompok ak : anggotaKelas) {
            if (ak.getKelompok() == null || ak.getMahasiswa() == null) {
                continue;
            }
            Integer kelId = ak.getKelompok().getIdKelompok();
            anggotaByKelompokId
                .computeIfAbsent(kelId, k -> new ArrayList<>())
                .add(new AnggotaItemDTO(ak.getMahasiswa().getNpm(), ak.getMahasiswa().getNama()));

            if (idKelompokFilter == null || idKelompokFilter.equals(kelId)) {
                targetNpms.add(ak.getMahasiswa().getNpm());
            }
        }

        List<PesertaKelas> pesertaMahasiswa = targetNpms.isEmpty()
            ? Collections.emptyList()
            : pesertaKelasRepository.findByNpmInAndSemesterWithDetails(targetNpms, semester);

        Set<Integer> studentKelasIds = new LinkedHashSet<>();
        Set<Integer> studentMatkulBukaIds = new LinkedHashSet<>();
        for (PesertaKelas pk : pesertaMahasiswa) {
            if (pk.getKelas() != null) {
                studentKelasIds.add(pk.getKelas().getIdKelas());
                if (pk.getKelas().getMataKuliahBuka() != null) {
                    studentMatkulBukaIds.add(pk.getKelas().getMataKuliahBuka().getIdMatkulBuka());
                }
            }
        }

        List<Kuliah> kuliahMahasiswa = (!isPekanUjian && !studentKelasIds.isEmpty())
            ? kuliahRepository.findByHariAndKelasIdsAndSemesterWithDetails(hari, studentKelasIds, semester)
            : Collections.emptyList();

        List<Ujian> ujianMahasiswa = studentMatkulBukaIds.isEmpty()
            ? Collections.emptyList()
            : ujianRepository.findBySemesterAndTanggalAndMatkulBukaIds(semester, tanggal, studentMatkulBukaIds);

        List<AnggotaKelompok> anggotaSemuaKelasMahasiswa = targetNpms.isEmpty()
            ? Collections.emptyList()
            : anggotaKelompokRepository.findByMahasiswaNpmInWithDetails(targetNpms);

        Set<Integer> studentKelompokIds = new LinkedHashSet<>();
        for (AnggotaKelompok ak : anggotaSemuaKelasMahasiswa) {
            if (ak.getKelompok() != null) {
                studentKelompokIds.add(ak.getKelompok().getIdKelompok());
            }
        }

        List<Presentasi> presentasiMahasiswa = studentKelompokIds.isEmpty()
            ? Collections.emptyList()
            : presentasiRepository.findBySemesterAndTanggalAndKelompokIdsWithDetails(semester, tanggal, studentKelompokIds);

        List<Kuliah> kuliahRuangan = isPekanUjian
            ? Collections.emptyList()
            : kuliahRepository.findByHariAndRuanganAndSemesterWithDetails(hari, ruangan, semester);
        List<Ujian> ujianRuangan = ujianRepository.findBySemesterAndTanggalAndRuanganWithDetails(semester, tanggal, ruangan);
        List<Presentasi> presentasiRuangan = presentasiRepository.findBySemesterAndTanggalAndRuanganWithDetails(semester, tanggal, ruangan);

        List<Presentasi> presentasiKelasIni = presentasiRepository.findByKelasIdWithDetails(idKelas);
        Map<Integer, Presentasi> presentasiByKelompokId = new HashMap<>();
        for (Presentasi p : presentasiKelasIni) {
            if (p.getKelompok() != null) {
                presentasiByKelompokId.put(p.getKelompok().getIdKelompok(), p);
            }
        }

        Map<Integer, Kelompok> kelompokById = new HashMap<>();
        for (Kelompok k : kelompokList) {
            kelompokById.put(k.getIdKelompok(), k);
        }

        return new BatchConflictContext(
            idKelas,
            dosenIds,
            kelompokById,
            anggotaByKelompokId,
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
            presentasiByKelompokId
        );
    }

    private Presentasi findClassPresentasiInSlot(
        BatchConflictContext context,
        Integer idKelas,
        String ruangan,
        LocalTime slotStart,
        LocalTime slotEnd
    ) {
        for (Presentasi p : context.presentasiRuangan()) {
            if (p.getKelompok() != null
                && p.getKelompok().getKelas() != null
                && idKelas.equals(p.getKelompok().getKelas().getIdKelas())
                && p.getRuangan() != null
                && p.getRuangan().equalsIgnoreCase(ruangan)
                && isOverlapping(slotStart, slotEnd, p.getJamMulai(), p.getJamSelesai())) {
                return p;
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
        List<KonflikDetailDTO> conflicts = new ArrayList<>();
        Set<String> dedupKeys = new LinkedHashSet<>();

        if (checkKelompokAlreadyScheduled && idKelompok != null) {
            Presentasi existing = context.presentasiByKelompokId().get(idKelompok);
            if (existing != null) {
                Kelompok kel = context.kelompokById().get(idKelompok);
                int noKel = (kel != null && kel.getNoKelompok() != null) ? kel.getNoKelompok().intValue() : 1;
                String desc = String.format(
                    "Bentrok Kelompok: Kelompok %d sudah memiliki jadwal presentasi pada %s (%s - %s di %s)",
                    noKel,
                    existing.getTanggal(),
                    existing.getJamMulai().format(TIME_FMT),
                    existing.getJamSelesai().format(TIME_FMT),
                    existing.getRuangan()
                );
                addConflict(conflicts, dedupKeys, "KELOMPOK", "Bentrok Kelompok", desc);
            }
        }

        // DIMENSI 3: Ruangan (exclude the current class's own regular lecture slot so Priority Slot is allowed!)
        for (Kuliah kul : context.kuliahRuangan()) {
            if (context.idKelas().equals(kul.getKelas().getIdKelas())) {
                continue;
            }
            if (isOverlapping(jamMulai, jamSelesai, kul.getJamMulai(), kul.getJamSelesai())) {
                String kodeMk = kul.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
                String namaMk = kul.getKelas().getMataKuliahBuka().getMatakuliah().getNama();
                String desc = String.format(
                    "Bentrok Ruangan: %s terpakai kuliah reguler %s %s (%s - %s)",
                    ruangan,
                    kodeMk,
                    namaMk,
                    kul.getJamMulai().format(TIME_FMT),
                    kul.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "RUANGAN", "Bentrok Ruangan", desc);
            }
        }

        for (Ujian u : context.ujianRuangan()) {
            if (isOverlapping(jamMulai, jamSelesai, u.getJamMulai(), u.getJamSelesai())) {
                String kodeMk = u.getMataKuliahBuka().getMatakuliah().getIdMatkul();
                String namaMk = u.getMataKuliahBuka().getMatakuliah().getNama();
                String desc = String.format(
                    "Bentrok Ruangan: %s terpakai %s %s %s (%s - %s)",
                    ruangan,
                    u.getJenisUjian(),
                    kodeMk,
                    namaMk,
                    u.getJamMulai().format(TIME_FMT),
                    u.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "RUANGAN", "Bentrok Ruangan", desc);
            }
        }

        for (Presentasi p : context.presentasiRuangan()) {
            if (idKelompok != null && p.getKelompok() != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                continue;
            }
            if (isOverlapping(jamMulai, jamSelesai, p.getJamMulai(), p.getJamSelesai())) {
                String kodeMk = p.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
                int noKel = p.getKelompok().getNoKelompok() != null ? p.getKelompok().getNoKelompok().intValue() : 1;
                String desc = String.format(
                    "Bentrok Ruangan: %s telah digunakan presentasi Kelompok %d %s (%s - %s)",
                    ruangan,
                    noKel,
                    kodeMk,
                    p.getJamMulai().format(TIME_FMT),
                    p.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "RUANGAN", "Bentrok Ruangan", desc);
            }
        }

        // DIMENSI 1: Dosen Pengampu Kelas (exclude the current class's own regular lecture slot)
        for (Kuliah kul : context.kuliahDosen()) {
            if (context.idKelas().equals(kul.getKelas().getIdKelas())) {
                continue;
            }
            if (isOverlapping(jamMulai, jamSelesai, kul.getJamMulai(), kul.getJamSelesai())) {
                String namaDosen = kul.getDosenPengajar() != null ? kul.getDosenPengajar().getNama() : "Dosen Pengampu";
                String kodeMk = kul.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
                String namaMk = kul.getKelas().getMataKuliahBuka().getMatakuliah().getNama();
                String desc = String.format(
                    "Bentrok Dosen: %s memiliki jadwal mengajar %s %s (%s - %s)",
                    namaDosen,
                    kodeMk,
                    namaMk,
                    kul.getJamMulai().format(TIME_FMT),
                    kul.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "DOSEN", "Bentrok Dosen", desc);
            }
        }

        for (PengawasUjian pu : context.pengawasDosen()) {
            Ujian u = pu.getUjian();
            if (u != null && isOverlapping(jamMulai, jamSelesai, u.getJamMulai(), u.getJamSelesai())) {
                String namaDosen = pu.getDosen() != null ? pu.getDosen().getNama() : "Dosen Pengampu";
                String kodeMk = u.getMataKuliahBuka().getMatakuliah().getIdMatkul();
                String desc = String.format(
                    "Bentrok Dosen: %s bertugas mengawas ujian %s %s (%s - %s)",
                    namaDosen,
                    u.getJenisUjian(),
                    kodeMk,
                    u.getJamMulai().format(TIME_FMT),
                    u.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "DOSEN", "Bentrok Dosen", desc);
            }
        }

        for (Presentasi p : context.presentasiTanggalAll()) {
            if (p.getKelompok() == null || p.getKelompok().getKelas() == null) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                continue;
            }
            Kelas pKelas = p.getKelompok().getKelas();
            boolean taughtBySameLecturer = false;
            if (pKelas.getPenanggungJawab() != null
                && context.dosenIds().contains(pKelas.getPenanggungJawab().getNomorIndukDosen())) {
                taughtBySameLecturer = true;
            } else if (pKelas.getMataKuliahBuka() != null
                && pKelas.getMataKuliahBuka().getKoordinator() != null
                && context.dosenIds().contains(pKelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen())) {
                taughtBySameLecturer = true;
            }

            if (taughtBySameLecturer && isOverlapping(jamMulai, jamSelesai, p.getJamMulai(), p.getJamSelesai())) {
                String kodeMk = pKelas.getMataKuliahBuka().getMatakuliah().getIdMatkul();
                int noKel = p.getKelompok().getNoKelompok() != null ? p.getKelompok().getNoKelompok().intValue() : 1;
                String desc = String.format(
                    "Bentrok Dosen: Menguji presentasi Kelompok %d pada kelas %s (%s - %s)",
                    noKel,
                    kodeMk,
                    p.getJamMulai().format(TIME_FMT),
                    p.getJamSelesai().format(TIME_FMT)
                );
                addConflict(conflicts, dedupKeys, "DOSEN", "Bentrok Dosen", desc);
            }
        }

        // DIMENSI 2: Mahasiswa Anggota Kelompok (exclude the current class's own regular lecture slot)
        Map<Integer, List<PesertaKelas>> pesertaByKelasId = new HashMap<>();
        Map<Integer, List<PesertaKelas>> pesertaByMatkulBukaId = new HashMap<>();
        for (PesertaKelas pk : context.pesertaMahasiswa()) {
            if (pk.getKelas() != null) {
                pesertaByKelasId.computeIfAbsent(pk.getKelas().getIdKelas(), k -> new ArrayList<>()).add(pk);
                if (pk.getKelas().getMataKuliahBuka() != null) {
                    pesertaByMatkulBukaId
                        .computeIfAbsent(pk.getKelas().getMataKuliahBuka().getIdMatkulBuka(), k -> new ArrayList<>())
                        .add(pk);
                }
            }
        }

        for (Kuliah kul : context.kuliahMahasiswa()) {
            if (context.idKelas().equals(kul.getKelas().getIdKelas())) {
                continue;
            }
            if (isOverlapping(jamMulai, jamSelesai, kul.getJamMulai(), kul.getJamSelesai())) {
                List<PesertaKelas> affectedStudents = pesertaByKelasId.getOrDefault(kul.getKelas().getIdKelas(), Collections.emptyList());
                String kodeMk = kul.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
                for (PesertaKelas pk : affectedStudents) {
                    String namaMhs = pk.getMahasiswa() != null ? pk.getMahasiswa().getNama() : "Mahasiswa";
                    String desc = String.format(
                        "Bentrok Mahasiswa: %s memiliki jadwal kuliah %s (%s - %s)",
                        namaMhs,
                        kodeMk,
                        kul.getJamMulai().format(TIME_FMT),
                        kul.getJamSelesai().format(TIME_FMT)
                    );
                    addConflict(conflicts, dedupKeys, "MAHASISWA", "Bentrok Mahasiswa", desc);
                }
            }
        }

        for (Ujian u : context.ujianMahasiswa()) {
            if (isOverlapping(jamMulai, jamSelesai, u.getJamMulai(), u.getJamSelesai())) {
                Integer mkbId = u.getMataKuliahBuka().getIdMatkulBuka();
                List<PesertaKelas> affectedStudents = pesertaByMatkulBukaId.getOrDefault(mkbId, Collections.emptyList());
                String kodeMk = u.getMataKuliahBuka().getMatakuliah().getIdMatkul();
                for (PesertaKelas pk : affectedStudents) {
                    String namaMhs = pk.getMahasiswa() != null ? pk.getMahasiswa().getNama() : "Mahasiswa";
                    String desc = String.format(
                        "Bentrok Mahasiswa: %s memiliki jadwal %s %s (%s - %s)",
                        namaMhs,
                        u.getJenisUjian(),
                        kodeMk,
                        u.getJamMulai().format(TIME_FMT),
                        u.getJamSelesai().format(TIME_FMT)
                    );
                    addConflict(conflicts, dedupKeys, "MAHASISWA", "Bentrok Mahasiswa", desc);
                }
            }
        }

        Map<Integer, List<AnggotaKelompok>> anggotaByKelompokAll = new HashMap<>();
        for (AnggotaKelompok ak : context.anggotaSemuaKelasMahasiswa()) {
            if (ak.getKelompok() != null) {
                anggotaByKelompokAll
                    .computeIfAbsent(ak.getKelompok().getIdKelompok(), k -> new ArrayList<>())
                    .add(ak);
            }
        }

        for (Presentasi p : context.presentasiMahasiswa()) {
            if (p.getKelompok() == null) {
                continue;
            }
            if (idKelompok != null && idKelompok.equals(p.getKelompok().getIdKelompok())) {
                continue;
            }
            if (isOverlapping(jamMulai, jamSelesai, p.getJamMulai(), p.getJamSelesai())) {
                String kodeMk = p.getKelompok().getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul();
                List<AnggotaKelompok> affected = anggotaByKelompokAll.getOrDefault(p.getKelompok().getIdKelompok(), Collections.emptyList());
                for (AnggotaKelompok ak : affected) {
                    String namaMhs = ak.getMahasiswa() != null ? ak.getMahasiswa().getNama() : "Mahasiswa";
                    String desc = String.format(
                        "Bentrok Mahasiswa: %s memiliki jadwal presentasi pada mata kuliah %s (%s - %s)",
                        namaMhs,
                        kodeMk,
                        p.getJamMulai().format(TIME_FMT),
                        p.getJamSelesai().format(TIME_FMT)
                    );
                    addConflict(conflicts, dedupKeys, "MAHASISWA", "Bentrok Mahasiswa", desc);
                }
            }
        }

        return conflicts;
    }

    private void addConflict(
        List<KonflikDetailDTO> list,
        Set<String> seenKeys,
        String dimensi,
        String ringkasan,
        String deskripsi
    ) {
        String key = dimensi + "::" + deskripsi;
        if (seenKeys.add(key)) {
            list.add(new KonflikDetailDTO(dimensi, ringkasan, deskripsi));
        }
    }

    private PresentasiTerjadwalDTO toPresentasiTerjadwalDTO(Presentasi p, BatchConflictContext context) {
        Kelompok kel = p.getKelompok();
        Integer idKel = kel.getIdKelompok();
        int nomor = kel.getNoKelompok() != null ? kel.getNoKelompok().intValue() : 1;
        String topik = (kel.getTopik() != null && !kel.getTopik().isBlank())
            ? kel.getTopik().trim()
            : ("Kelompok " + nomor);
        int durasi = computeDurationMinutes(p.getJamMulai(), p.getJamSelesai(), DURASI_DEFAULT_MENIT);
        String kodeKelas = kel.getKelas() != null ? kel.getKelas().getKodeKelas() : null;
        String namaMatkul = (kel.getKelas() != null
            && kel.getKelas().getMataKuliahBuka() != null
            && kel.getKelas().getMataKuliahBuka().getMatakuliah() != null)
            ? kel.getKelas().getMataKuliahBuka().getMatakuliah().getNama()
            : "Mata Kuliah";

        List<AnggotaItemDTO> anggota = context.anggotaByKelompokId().getOrDefault(idKel, Collections.emptyList());

        return new PresentasiTerjadwalDTO(
            p.getIdPresentasi(),
            idKel,
            nomor,
            topik,
            p.getTanggal().toString(),
            p.getJamMulai().format(TIME_FMT),
            p.getJamSelesai().format(TIME_FMT),
            p.getRuangan(),
            durasi,
            p.getCatatan(),
            kodeKelas,
            namaMatkul,
            anggota
        );
    }

    private int resolveKelompokDurasi(Kelompok kel) {
        if (kel != null && kel.getDurasiPresentasi() != null && kel.getDurasiPresentasi() > 0) {
            return kel.getDurasiPresentasi().intValue();
        }
        return DURASI_DEFAULT_MENIT;
    }

    private Kelompok findKelompokById(List<Kelompok> list, Integer idKelompok) {
        if (list == null || idKelompok == null) {
            return null;
        }
        for (Kelompok k : list) {
            if (idKelompok.equals(k.getIdKelompok())) {
                return k;
            }
        }
        return null;
    }

    private int computeDurationMinutes(LocalTime start, LocalTime end, int defaultMinutes) {
        if (start == null || end == null || !end.isAfter(start)) {
            return defaultMinutes;
        }
        return (int) Duration.between(start, end).toMinutes();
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
            String trimmed = raw.trim();
            return trimmed.length() == 5 ? LocalTime.parse(trimmed, TIME_FMT) : LocalTime.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Format jam tidak valid. Gunakan HH:mm.");
        }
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
        return (dariToken != null && !dariToken.isBlank()) ? dariToken : dosenIdDariRequest;
    }

    private LocalTime parseTimeOrDefault(String rawTime, LocalTime fallback) {
        if (rawTime == null || rawTime.isBlank()) {
            return fallback;
        }
        try {
            String trimmed = rawTime.trim();
            if (trimmed.length() == 5) {
                return LocalTime.parse(trimmed, TIME_FMT);
            }
            return LocalTime.parse(trimmed);
        } catch (Exception e) {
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
        Map<Integer, Presentasi> presentasiByKelompokId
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
