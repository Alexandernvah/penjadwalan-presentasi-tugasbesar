package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.jadwalmengawas.DosenRingkasDTO;
import com.unpar.scheduler.dto.jadwalmengawas.JadwalMengawasActionResponseDTO;
import com.unpar.scheduler.dto.jadwalmengawas.JadwalMengawasResponseDTO;
import com.unpar.scheduler.dto.jadwalmengawas.PilihMengawasRequestDTO;
import com.unpar.scheduler.dto.jadwalmengawas.UjianMengawasItemDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional
public class JadwalMengawasService {

    public static final int MAX_PROCTORS_PER_EXAM = 3;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] NAMA_HARI = {
        "", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    };

    private final DosenRepository dosenRepository;
    private final UjianRepository ujianRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final KelasRepository kelasRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final PresentasiRepository presentasiRepository;

    /** Pengawas dikelompokkan per ujian, ditambah daftar pengawasan milik dosen yang sedang login. */
    private record DataPengawas(
        Map<Integer, Map<String, DosenRingkasDTO>> pengawasPerUjian,
        List<PengawasUjian> pengawasanDosen
    ) {
    }

    public JadwalMengawasService(
        DosenRepository dosenRepository,
        UjianRepository ujianRepository,
        PengawasUjianRepository pengawasUjianRepository,
        KelasRepository kelasRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        PresentasiRepository presentasiRepository
    ) {
        this.dosenRepository = dosenRepository;
        this.ujianRepository = ujianRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.kelasRepository = kelasRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.presentasiRepository = presentasiRepository;
    }

    @Transactional(readOnly = true)
    public JadwalMengawasResponseDTO getJadwalMengawas(String nidn) {
        return getJadwalMengawas(nidn, null);
    }

    private record DaftarUjianSemester(
        List<UjianMengawasItemDTO> pengawasanDosen,
        List<UjianMengawasItemDTO> semuaUjian
    ) {
    }

    @Transactional(readOnly = true)
    public JadwalMengawasResponseDTO getJadwalMengawas(String nidn, String requestedSemester) {
        String targetNidn = normalizeNidn(nidn);
        List<SemesterOptionDTO> semesterOptions = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        Optional<String> semesterTerbaru = semesterTerbaru(semesterOptions);
        String activeSemester = tentukanSemesterAktif(requestedSemester, semesterTerbaru);

        if (activeSemester == null || activeSemester.isEmpty()) {
            return new JadwalMengawasResponseDTO(
                DosenDashboardService.formatSemesterLabel(null),
                null,
                null,
                true,
                semesterOptions,
                Collections.emptyList(),
                Collections.emptyList()
            );
        }

        boolean isSemesterTerbaru = semesterTerbaru.isEmpty() || semesterTerbaru.get().equals(activeSemester);
        DaftarUjianSemester daftarUjian = susunDaftarUjianSemester(targetNidn, activeSemester);

        return new JadwalMengawasResponseDTO(
            DosenDashboardService.formatSemesterLabel(activeSemester),
            activeSemester,
            activeSemester,
            isSemesterTerbaru,
            semesterOptions,
            daftarUjian.pengawasanDosen(),
            daftarUjian.semuaUjian()
        );
    }

    private DaftarUjianSemester susunDaftarUjianSemester(String targetNidn, String activeSemester) {
        List<Ujian> daftarUjian = urutkanUjian(ujianRepository.findBySemesterWithDetails(activeSemester));
        DataPengawas dataPengawas = kelompokkanPengawas(
            pengawasUjianRepository.findBySemesterWithDetails(activeSemester), targetNidn
        );
        Set<Integer> idKelasDosen = extractKelasIds(
            kelasRepository.findKelasDosenPadaSemester(targetNidn, activeSemester)
        );
        List<Presentasi> presentasiSemester = presentasiRepository.findBySemesterWithDetails(activeSemester);

        List<UjianMengawasItemDTO> semuaUjian = new ArrayList<>();
        List<UjianMengawasItemDTO> pengawasanDosen = new ArrayList<>();
        for (Ujian ujian : daftarUjian) {
            List<DosenRingkasDTO> pengawasList = new ArrayList<>(
                dataPengawas.pengawasPerUjian().getOrDefault(ujian.getIdUjian(), Collections.emptyMap()).values()
            );
            boolean ditugaskanKeSaya = pengawasList.stream().anyMatch(pengawas -> targetNidn.equals(pengawas.nidn()));
            List<String> daftarKonflik = evaluateConflictsInMemory(
                targetNidn, activeSemester, ujian, idKelasDosen, dataPengawas.pengawasanDosen(), presentasiSemester
            );

            UjianMengawasItemDTO jadwalUjian = buatItemUjian(ujian, pengawasList, ditugaskanKeSaya, daftarKonflik);
            semuaUjian.add(jadwalUjian);
            if (ditugaskanKeSaya) {
                pengawasanDosen.add(jadwalUjian);
            }
        }
        return new DaftarUjianSemester(pengawasanDosen, semuaUjian);
    }

    public JadwalMengawasActionResponseDTO pilihJadwalMengawas(String nidn, PilihMengawasRequestDTO request) {
        String targetNidn = normalizeNidn(nidn);
        if (request == null || request.idUjian() == null) {
            throw new IllegalArgumentException("ID ujian wajib diisi.");
        }

        Ujian ujian = resolveUjian(request.idUjian());
        ensureSemesterTerbaru(ujian);
        Dosen dosen = resolveDosen(targetNidn, "Data dosen tidak ditemukan.");
        validasiSlotMengawas(ujian.getIdUjian(), targetNidn);

        List<String> daftarKonflik = findConflictsForLecturer(targetNidn, ujian);
        if (!daftarKonflik.isEmpty() && !Boolean.TRUE.equals(request.override())) {
            return new JadwalMengawasActionResponseDTO(
                false,
                true,
                "Jadwal mengawas bentrok dengan jadwal Anda.",
                daftarKonflik
            );
        }

        pengawasUjianRepository.save(new PengawasUjian(ujian, dosen));
        return new JadwalMengawasActionResponseDTO(
            true,
            false,
            "Jadwal Berhasil Disimpan",
            Collections.emptyList()
        );
    }

    private void validasiSlotMengawas(Integer idUjian, String targetNidn) {
        if (isDosenAssignedToUjian(idUjian, targetNidn)) {
            throw new IllegalArgumentException("Anda sudah terdaftar sebagai pengawas pada ujian ini.");
        }
        ensureProctorSlotAvailable(idUjian);
    }

    public JadwalMengawasActionResponseDTO batalkanJadwalMengawas(String nidn, Integer idUjian) {
        String targetNidn = normalizeNidn(nidn);
        if (idUjian == null) {
            throw new IllegalArgumentException("ID ujian wajib diisi.");
        }

        if (!isDosenAssignedToUjian(idUjian, targetNidn)) {
            throw new IllegalArgumentException("Anda belum terdaftar sebagai pengawas pada ujian ini.");
        }

        ujianRepository.findByIdWithDetails(idUjian)
            .or(() -> ujianRepository.findById(idUjian))
            .ifPresent(this::ensureSemesterTerbaru);

        removeProctorAssignment(idUjian, targetNidn);
        return new JadwalMengawasActionResponseDTO(
            true,
            false,
            "Jadwal mengawas berhasil dibatalkan.",
            Collections.emptyList()
        );
    }

    private Optional<String> semesterTerbaru(List<SemesterOptionDTO> semesterOptions) {
        if (semesterOptions.isEmpty()) {
            return resolveLatestSemesterFallback();
        }
        return Optional.of(semesterOptions.get(0).kode());
    }

    private String tentukanSemesterAktif(String requestedSemester, Optional<String> semesterTerbaru) {
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            return requestedSemester.trim();
        }
        return semesterTerbaru.orElse(null);
    }

    private List<Ujian> urutkanUjian(List<Ujian> daftarUjian) {
        List<Ujian> exams = new ArrayList<>(daftarUjian);
        exams.sort(
            Comparator.comparing(Ujian::getTanggal, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Ujian::getJamMulai, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Ujian::getIdUjian, Comparator.nullsLast(Comparator.naturalOrder()))
        );
        return exams;
    }

    private DataPengawas kelompokkanPengawas(List<PengawasUjian> semuaPengawas, String targetNidn) {
        Map<Integer, Map<String, DosenRingkasDTO>> pengawasPerUjian = new HashMap<>();
        List<PengawasUjian> pengawasanDosen = new ArrayList<>();

        for (PengawasUjian pengawas : semuaPengawas) {
            if (pengawas.getUjian() == null || pengawas.getDosen() == null) {
                continue;
            }
            String nidnPengawas = safeTrim(pengawas.getDosen().getNomorIndukDosen());
            pengawasPerUjian
                .computeIfAbsent(pengawas.getUjian().getIdUjian(), idUjian -> new LinkedHashMap<>())
                .put(nidnPengawas, new DosenRingkasDTO(nidnPengawas, pengawas.getDosen().getNama()));

            if (targetNidn.equals(nidnPengawas)) {
                pengawasanDosen.add(pengawas);
            }
        }
        return new DataPengawas(pengawasPerUjian, pengawasanDosen);
    }

    private UjianMengawasItemDTO buatItemUjian(
        Ujian ujian,
        List<DosenRingkasDTO> pengawasList,
        boolean isAssignedToMe,
        List<String> conflictDetails
    ) {
        MataKuliah mataKuliah = mataKuliahDari(ujian.getMataKuliahBuka());
        return new UjianMengawasItemDTO(
            ujian.getIdUjian(),
            kodeMatkul(mataKuliah),
            namaMatkul(mataKuliah, "-"),
            ujian.getJenisUjian(),
            formatTanggal(ujian.getTanggal()),
            namaHariDari(ujian.getTanggal()),
            formatTime(ujian.getJamMulai()),
            formatTime(ujian.getJamSelesai()),
            ujian.getRuangan(),
            pengawasList,
            pengawasList.size(),
            MAX_PROCTORS_PER_EXAM,
            isAssignedToMe,
            !conflictDetails.isEmpty(),
            conflictDetails
        );
    }

    private List<String> findConflictsForLecturer(String nidn, Ujian targetUjian) {
        if (targetUjian == null || targetUjian.getTanggal() == null) {
            return Collections.emptyList();
        }
        LocalDate tanggal = targetUjian.getTanggal();
        String activeSemester = resolveSemesterForExam(targetUjian);

        List<PengawasUjian> proctoringCandidates;
        List<Presentasi> presentasiCandidates;
        Set<Integer> associatedKelasIds;
        if (activeSemester != null) {
            proctoringCandidates = pengawasUjianRepository.findByDosenAndSemesterWithDetails(nidn, activeSemester);
            presentasiCandidates = presentasiRepository.findBySemesterWithDetails(activeSemester);
            associatedKelasIds = extractKelasIds(kelasRepository.findKelasDosenPadaSemester(nidn, activeSemester));
        } else {
            proctoringCandidates = pengawasUjianRepository.findByTanggalAndDosenIdsWithDetails(tanggal, List.of(nidn));
            presentasiCandidates = presentasiRepository.findByTanggalWithDetails(tanggal);
            associatedKelasIds = Collections.emptySet();
        }

        return evaluateConflictsInMemory(
            nidn,
            activeSemester,
            targetUjian,
            associatedKelasIds,
            proctoringCandidates,
            presentasiCandidates
        );
    }

    private List<String> evaluateConflictsInMemory(
        String nidn,
        String activeSemester,
        Ujian targetUjian,
        Set<Integer> associatedKelasIds,
        List<PengawasUjian> proctoringList,
        List<Presentasi> presentasiList
    ) {
        if (targetUjian == null || targetUjian.getTanggal() == null) {
            return Collections.emptyList();
        }

        List<String> conflicts = new ArrayList<>();
        if (proctoringList != null) {
            for (PengawasUjian pengawas : proctoringList) {
                tambahKonflikPengawasan(conflicts, pengawas, targetUjian, nidn, activeSemester);
            }
        }
        if (presentasiList != null) {
            for (Presentasi presentasi : presentasiList) {
                tambahKonflikPresentasi(conflicts, presentasi, targetUjian, nidn, activeSemester, associatedKelasIds);
            }
        }
        return conflicts;
    }

    private void tambahKonflikPengawasan(
        List<String> conflicts,
        PengawasUjian pengawas,
        Ujian targetUjian,
        String nidn,
        String activeSemester
    ) {
        Ujian other = pengawas.getUjian();
        if (other == null || other.getTanggal() == null || !targetUjian.getTanggal().equals(other.getTanggal())) {
            return;
        }
        if (!matchesSemester(other.getMataKuliahBuka(), activeSemester)) {
            return;
        }
        if (targetUjian.getIdUjian() != null && targetUjian.getIdUjian().equals(other.getIdUjian())) {
            return;
        }
        if (pengawas.getDosen() != null && !nidn.equals(safeTrim(pengawas.getDosen().getNomorIndukDosen()))) {
            return;
        }
        if (!PenjadwalanService.isOverlapping(
            targetUjian.getJamMulai(), targetUjian.getJamSelesai(), other.getJamMulai(), other.getJamSelesai())) {
            return;
        }

        MataKuliah mataKuliah = mataKuliahDari(other.getMataKuliahBuka());
        String deskripsi = "Mengawas " + other.getJenisUjian() + " " + kodeMatkul(mataKuliah)
            + " - " + namaMatkul(mataKuliah, "Ujian")
            + " (" + other.getTanggal() + ", " + formatTime(other.getJamMulai()) + " - "
            + formatTime(other.getJamSelesai()) + ") di " + other.getRuangan();
        tambahJikaBelumAda(conflicts, deskripsi);
    }

    private void tambahKonflikPresentasi(
        List<String> conflicts,
        Presentasi presentasi,
        Ujian targetUjian,
        String nidn,
        String activeSemester,
        Set<Integer> associatedKelasIds
    ) {
        if (presentasi.getTanggal() == null || !targetUjian.getTanggal().equals(presentasi.getTanggal())) {
            return;
        }
        Kelompok kelompok = presentasi.getKelompok();
        Kelas kelas = null;
        if (kelompok != null) {
            kelas = kelompok.getKelas();
        }
        if (kelas == null || !matchesSemester(kelas.getMataKuliahBuka(), activeSemester)) {
            return;
        }
        if (!isLecturerAssociatedWithPresentation(kelas, nidn, associatedKelasIds)) {
            return;
        }
        if (!PenjadwalanService.isOverlapping(
            targetUjian.getJamMulai(), targetUjian.getJamSelesai(), presentasi.getJamMulai(), presentasi.getJamSelesai())) {
            return;
        }

        MataKuliah mataKuliah = mataKuliahDari(kelas.getMataKuliahBuka());
        String deskripsi = "Presentasi Tugas Besar " + kodeMatkul(mataKuliah)
            + " - " + namaMatkul(mataKuliah, "Tugas Besar")
            + " (Kelompok " + nomorKelompok(kelompok) + ") (" + presentasi.getTanggal() + ", "
            + formatTime(presentasi.getJamMulai()) + " - " + formatTime(presentasi.getJamSelesai())
            + ") di " + presentasi.getRuangan();
        tambahJikaBelumAda(conflicts, deskripsi);
    }

    private static void tambahJikaBelumAda(List<String> conflicts, String deskripsi) {
        if (!conflicts.contains(deskripsi)) {
            conflicts.add(deskripsi);
        }
    }

    private static short nomorKelompok(Kelompok kelompok) {
        if (kelompok.getNoKelompok() == null) {
            return 1;
        }
        return kelompok.getNoKelompok();
    }

    private static MataKuliah mataKuliahDari(MataKuliahBuka mkb) {
        if (mkb == null) {
            return null;
        }
        return mkb.getMatakuliah();
    }

    private static String kodeMatkul(MataKuliah mataKuliah) {
        if (mataKuliah == null) {
            return "-";
        }
        return safeTrim(mataKuliah.getIdMatkul());
    }

    private static String namaMatkul(MataKuliah mataKuliah, String namaDefault) {
        if (mataKuliah == null) {
            return namaDefault;
        }
        return mataKuliah.getNama();
    }

    private boolean isLecturerAssociatedWithPresentation(Kelas kelas, String nidn, Set<Integer> associatedKelasIds) {
        if (kelas == null) {
            return false;
        }
        if (kelas.getIdKelas() != null && associatedKelasIds != null && associatedKelasIds.contains(kelas.getIdKelas())) {
            return true;
        }
        if (kelas.getPenanggungJawab() != null
            && nidn.equals(safeTrim(kelas.getPenanggungJawab().getNomorIndukDosen()))) {
            return true;
        }
        return kelas.getMataKuliahBuka() != null
            && kelas.getMataKuliahBuka().getKoordinator() != null
            && nidn.equals(safeTrim(kelas.getMataKuliahBuka().getKoordinator().getNomorIndukDosen()));
    }

    private void ensureProctorSlotAvailable(Integer idUjian) {
        long currentCount = pengawasUjianRepository.countByUjian_IdUjian(idUjian);
        if (currentCount >= MAX_PROCTORS_PER_EXAM) {
            throw DosenException.conflict(
                "Kuota pengawas untuk ujian ini sudah penuh (maksimal " + MAX_PROCTORS_PER_EXAM + " pengawas)."
            );
        }
    }

    private String resolveSemesterForExam(Ujian ujian) {
        if (ujian != null && ujian.getMataKuliahBuka() != null && ujian.getMataKuliahBuka().getSemesterAkademik() != null) {
            String trimmed = ujian.getMataKuliahBuka().getSemesterAkademik().trim();
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        return resolveActiveSemesterCode().orElse(null);
    }

    private static boolean matchesSemester(MataKuliahBuka mkb, String activeSemester) {
        if (activeSemester == null || activeSemester.isBlank()) {
            return true;
        }
        if (mkb == null || mkb.getSemesterAkademik() == null) {
            return false;
        }
        return activeSemester.equals(mkb.getSemesterAkademik().trim());
    }

    private static Set<Integer> extractKelasIds(List<Kelas> kelasList) {
        Set<Integer> ids = new LinkedHashSet<>();
        if (kelasList == null) {
            return ids;
        }
        for (Kelas kelas : kelasList) {
            if (kelas != null && kelas.getIdKelas() != null) {
                ids.add(kelas.getIdKelas());
            }
        }
        return ids;
    }

    private Ujian resolveUjian(Integer idUjian) {
        return ujianRepository.findByIdWithDetails(idUjian)
            .or(() -> ujianRepository.findById(idUjian))
            .orElseThrow(() -> new IllegalArgumentException("Data ujian tidak ditemukan: " + idUjian));
    }

    private Dosen resolveDosen(String nidn, String notFoundMessage) {
        return dosenRepository.findByNomorIndukDosen(nidn)
            .orElseThrow(() -> new IllegalArgumentException(notFoundMessage));
    }

    private boolean isDosenAssignedToUjian(Integer idUjian, String nidn) {
        return pengawasUjianRepository.existsById(new PengawasUjianId(idUjian, nidn));
    }

    private void removeProctorAssignment(Integer idUjian, String nidn) {
        pengawasUjianRepository.deleteById(new PengawasUjianId(idUjian, nidn));
    }

    private void ensureSemesterTerbaru(Ujian ujian) {
        if (ujian == null || ujian.getMataKuliahBuka() == null || ujian.getMataKuliahBuka().getSemesterAkademik() == null) {
            return;
        }
        String examSemester = ujian.getMataKuliahBuka().getSemesterAkademik().trim();
        if (examSemester.isEmpty()) {
            return;
        }
        Optional<String> latest = resolveActiveSemesterCode();
        if (latest.isPresent() && !latest.get().equals(examSemester)) {
            throw DosenException.badRequest(
                "Semester lampau bersifat hanya-baca. Pengelolaan jadwal mengawas hanya dapat dilakukan pada semester terbaru."
            );
        }
    }

    /** Semester aktif = semester terbaru pada mata kuliah yang dibuka (sama dengan halaman admin dan mahasiswa). */
    private Optional<String> resolveActiveSemesterCode() {
        List<SemesterOptionDTO> options = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        return semesterTerbaru(options);
    }

    private Optional<String> resolveLatestSemesterFallback() {
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(code -> !code.isEmpty());
    }

    private static String normalizeNidn(String nidn) {
        if (nidn == null || nidn.isBlank()) {
            throw DosenException.badRequest("Identitas dosen tidak ditemukan. Silakan login ulang.");
        }
        return nidn.trim();
    }

    private static String safeTrim(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    private static String formatTime(LocalTime time) {
        if (time == null) {
            return "";
        }
        return time.format(TIME_FMT);
    }

    private static String formatTanggal(LocalDate tanggal) {
        if (tanggal == null) {
            return "";
        }
        return tanggal.toString();
    }

    private static String namaHariDari(LocalDate tanggal) {
        if (tanggal == null) {
            return "-";
        }
        return namaHari(tanggal.getDayOfWeek().getValue());
    }

    private static String namaHari(int hari) {
        if (hari < 1 || hari > 7) {
            return "-";
        }
        return NAMA_HARI[hari];
    }
}
