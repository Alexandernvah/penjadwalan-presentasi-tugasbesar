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

    @Transactional(readOnly = true)
    public JadwalMengawasResponseDTO getJadwalMengawas(String nidn, String requestedSemester) {
        String targetNidn = normalizeNidn(nidn);
        List<SemesterOptionDTO> semesterOptions = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        Optional<String> latestOpt;
        if (!semesterOptions.isEmpty()) {
            latestOpt = Optional.of(semesterOptions.get(0).kode());
        } else {
            latestOpt = resolveLatestSemesterFallback();
        }

        String activeSemester;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            activeSemester = requestedSemester.trim();
        } else {
            activeSemester = latestOpt.orElse(null);
        }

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

        boolean isSemesterTerbaru;
        if (latestOpt.isEmpty()) {
            isSemesterTerbaru = true;
        } else {
            isSemesterTerbaru = latestOpt.get().equals(activeSemester);
        }
        String semesterLabel = DosenDashboardService.formatSemesterLabel(activeSemester);

        List<Ujian> exams = new ArrayList<>(ujianRepository.findBySemesterWithDetails(activeSemester));
        exams.sort(
            Comparator.comparing(Ujian::getTanggal, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Ujian::getJamMulai, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Ujian::getIdUjian, Comparator.nullsLast(Comparator.naturalOrder()))
        );

        List<PengawasUjian> allProctors = pengawasUjianRepository.findBySemesterWithDetails(activeSemester);
        Map<Integer, Map<String, DosenRingkasDTO>> proctorsByExam = new HashMap<>();
        List<PengawasUjian> lecturerProctoring = new ArrayList<>();

        for (PengawasUjian pu : allProctors) {
            if (pu.getUjian() == null || pu.getDosen() == null) {
                continue;
            }
            Integer idUjian = pu.getUjian().getIdUjian();
            String proctorNidn = safeTrim(pu.getDosen().getNomorIndukDosen());
            proctorsByExam
                .computeIfAbsent(idUjian, k -> new LinkedHashMap<>())
                .put(proctorNidn, new DosenRingkasDTO(proctorNidn, pu.getDosen().getNama()));

            if (targetNidn.equals(proctorNidn)) {
                lecturerProctoring.add(pu);
            }
        }

        Set<Integer> associatedKelasIds = extractKelasIds(
            kelasRepository.findKelasDosenPadaSemester(targetNidn, activeSemester)
        );
        List<Presentasi> semesterPresentations = presentasiRepository.findBySemesterWithDetails(activeSemester);

        List<UjianMengawasItemDTO> semesterExams = new ArrayList<>();
        List<UjianMengawasItemDTO> myProctoringList = new ArrayList<>();

        for (Ujian ujian : exams) {
            MataKuliahBuka mkb = ujian.getMataKuliahBuka();
            MataKuliah mk = mkb != null ? mkb.getMatakuliah() : null;
            String kodeMatkul = mk != null ? safeTrim(mk.getIdMatkul()) : "-";
            String namaMatkul = mk != null ? mk.getNama() : "-";

            List<DosenRingkasDTO> pengawasList = new ArrayList<>(
                proctorsByExam.getOrDefault(ujian.getIdUjian(), Collections.emptyMap()).values()
            );
            boolean isAssignedToMe = pengawasList.stream().anyMatch(p -> targetNidn.equals(p.nidn()));

            List<String> conflictDetails = evaluateConflictsInMemory(
                targetNidn,
                activeSemester,
                ujian,
                associatedKelasIds,
                lecturerProctoring,
                semesterPresentations
            );

            String hari = ujian.getTanggal() != null
                ? namaHari(ujian.getTanggal().getDayOfWeek().getValue())
                : "-";

            UjianMengawasItemDTO item = new UjianMengawasItemDTO(
                ujian.getIdUjian(),
                kodeMatkul,
                namaMatkul,
                ujian.getJenisUjian(),
                ujian.getTanggal() != null ? ujian.getTanggal().toString() : "",
                hari,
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

            semesterExams.add(item);
            if (isAssignedToMe) {
                myProctoringList.add(item);
            }
        }

        return new JadwalMengawasResponseDTO(
            semesterLabel,
            activeSemester,
            activeSemester,
            isSemesterTerbaru,
            semesterOptions,
            myProctoringList,
            semesterExams
        );
    }

    public JadwalMengawasActionResponseDTO pilihJadwalMengawas(String nidn, PilihMengawasRequestDTO request) {
        String targetNidn = normalizeNidn(nidn);
        if (request == null || request.idUjian() == null) {
            throw new IllegalArgumentException("ID ujian wajib diisi.");
        }

        Ujian ujian = resolveUjian(request.idUjian());
        ensureSemesterTerbaru(ujian);
        Dosen dosen = resolveDosen(targetNidn, "Data dosen tidak ditemukan.");

        if (isDosenAssignedToUjian(ujian.getIdUjian(), targetNidn)) {
            throw new IllegalArgumentException("Anda sudah terdaftar sebagai pengawas pada ujian ini.");
        }

        ensureProctorSlotAvailable(ujian.getIdUjian());

        List<String> conflicts = findConflictsForLecturer(targetNidn, ujian);
        boolean override = Boolean.TRUE.equals(request.override());

        if (!conflicts.isEmpty() && !override) {
            return new JadwalMengawasActionResponseDTO(
                false,
                true,
                "Jadwal mengawas bentrok dengan jadwal Anda.",
                conflicts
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

    /**
     * Regular weekly lectures are intentionally excluded because classes do not run during exam weeks.
     * Conflicts are scoped strictly to active-semester exact-date overlaps on exam proctoring and presentations.
     */
    private List<String> findConflictsForLecturer(String nidn, Ujian targetUjian) {
        if (targetUjian == null || targetUjian.getTanggal() == null) {
            return Collections.emptyList();
        }
        LocalDate tanggal = targetUjian.getTanggal();
        String activeSemester = resolveSemesterForExam(targetUjian);

        List<PengawasUjian> proctoringCandidates = activeSemester != null
            ? pengawasUjianRepository.findByDosenAndSemesterWithDetails(nidn, activeSemester)
            : pengawasUjianRepository.findByTanggalAndDosenIdsWithDetails(tanggal, List.of(nidn));

        List<Presentasi> presentasiCandidates = activeSemester != null
            ? presentasiRepository.findBySemesterWithDetails(activeSemester)
            : presentasiRepository.findByTanggalWithDetails(tanggal);

        Set<Integer> associatedKelasIds = activeSemester != null
            ? extractKelasIds(kelasRepository.findKelasDosenPadaSemester(nidn, activeSemester))
            : Collections.emptySet();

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

        LocalDate tanggal = targetUjian.getTanggal();
        LocalTime mulai = targetUjian.getJamMulai();
        LocalTime selesai = targetUjian.getJamSelesai();
        List<String> conflicts = new ArrayList<>();

        if (proctoringList != null) {
            for (PengawasUjian pu : proctoringList) {
                Ujian other = pu.getUjian();
                if (other == null || other.getTanggal() == null || !tanggal.equals(other.getTanggal())) {
                    continue;
                }
                if (!matchesSemester(other.getMataKuliahBuka(), activeSemester)) {
                    continue;
                }
                if (targetUjian.getIdUjian() != null && targetUjian.getIdUjian().equals(other.getIdUjian())) {
                    continue;
                }
                if (pu.getDosen() != null && !nidn.equals(safeTrim(pu.getDosen().getNomorIndukDosen()))) {
                    continue;
                }
                if (PenjadwalanService.isOverlapping(mulai, selesai, other.getJamMulai(), other.getJamSelesai())) {
                    MataKuliah mk = other.getMataKuliahBuka() != null
                        ? other.getMataKuliahBuka().getMatakuliah()
                        : null;
                    String kodeMk = mk != null ? safeTrim(mk.getIdMatkul()) : "-";
                    String namaMk = mk != null ? mk.getNama() : "Ujian";
                    String desc = "Mengawas " + other.getJenisUjian() + " " + kodeMk + " - " + namaMk
                        + " (" + other.getTanggal() + ", " + formatTime(other.getJamMulai()) + " - "
                        + formatTime(other.getJamSelesai()) + ") di " + other.getRuangan();
                    if (!conflicts.contains(desc)) {
                        conflicts.add(desc);
                    }
                }
            }
        }

        if (presentasiList != null) {
            for (Presentasi p : presentasiList) {
                if (p.getTanggal() == null || !tanggal.equals(p.getTanggal())) {
                    continue;
                }
                Kelompok kel = p.getKelompok();
                Kelas k = kel != null ? kel.getKelas() : null;
                if (k == null || !matchesSemester(k.getMataKuliahBuka(), activeSemester)) {
                    continue;
                }
                if (!isLecturerAssociatedWithPresentation(k, nidn, associatedKelasIds)) {
                    continue;
                }
                if (PenjadwalanService.isOverlapping(mulai, selesai, p.getJamMulai(), p.getJamSelesai())) {
                    MataKuliah mk = k.getMataKuliahBuka() != null
                        ? k.getMataKuliahBuka().getMatakuliah()
                        : null;
                    String kodeMk = mk != null ? safeTrim(mk.getIdMatkul()) : "-";
                    String namaMk = mk != null ? mk.getNama() : "Tugas Besar";
                    short noKel = kel.getNoKelompok() != null ? kel.getNoKelompok() : 1;
                    String desc = "Presentasi Tugas Besar " + kodeMk + " - " + namaMk
                        + " (Kelompok " + noKel + ") (" + p.getTanggal() + ", "
                        + formatTime(p.getJamMulai()) + " - " + formatTime(p.getJamSelesai())
                        + ") di " + p.getRuangan();
                    if (!conflicts.contains(desc)) {
                        conflicts.add(desc);
                    }
                }
            }
        }

        return conflicts;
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
        if (kelasList != null) {
            for (Kelas k : kelasList) {
                if (k != null && k.getIdKelas() != null) {
                    ids.add(k.getIdKelas());
                }
            }
        }
        return ids;
    }

    private Ujian resolveUjian(Integer idUjian) {
        Optional<Ujian> withDetails = ujianRepository.findByIdWithDetails(idUjian);
        if (withDetails.isPresent()) {
            return withDetails.get();
        }
        return ujianRepository.findById(idUjian)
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
        if (!options.isEmpty()) {
            return Optional.of(options.get(0).kode());
        }
        return resolveLatestSemesterFallback();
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
        return value != null ? value.trim() : "";
    }

    private static String formatTime(LocalTime time) {
        return time != null ? time.format(TIME_FMT) : "";
    }

    private static String namaHari(int hari) {
        return hari >= 1 && hari <= 7 ? NAMA_HARI[hari] : "-";
    }
}
