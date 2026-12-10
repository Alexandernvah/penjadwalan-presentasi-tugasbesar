package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.jadwalpribadi.JadwalPresentasiItemDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalPribadiDosenResponseDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalRutinItemDTO;
import com.unpar.scheduler.dto.jadwalpribadi.JadwalUjianItemDTO;
import com.unpar.scheduler.dto.jadwalpribadi.MahasiswaSederhanaDTO;
import com.unpar.scheduler.dto.kalender.AgendaPekananItemDTO;
import com.unpar.scheduler.dto.kalender.KalenderPekananDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.model.entity.Presentasi;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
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
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Menyusun agenda pribadi dosen: jadwal mengajar rutin, pengawasan ujian, dan presentasi tugas besar.
 * Semua data berasal dari database. Dosen yang tidak ditemukan menghasilkan galat; dosen tanpa kelas,
 * ujian, atau presentasi menerima daftar kosong.
 */
@Service
@Transactional(readOnly = true)
public class JadwalPribadiDosenService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] NAMA_HARI = {
        "", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    };

    private final DosenRepository dosenRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final PresentasiRepository presentasiRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final UjianRepository ujianRepository;

    public JadwalPribadiDosenService(
        DosenRepository dosenRepository,
        KelasRepository kelasRepository,
        KuliahRepository kuliahRepository,
        PesertaKelasRepository pesertaKelasRepository,
        PengawasUjianRepository pengawasUjianRepository,
        PresentasiRepository presentasiRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        UjianRepository ujianRepository
    ) {
        this.dosenRepository = dosenRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.presentasiRepository = presentasiRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.ujianRepository = ujianRepository;
    }

    public JadwalPribadiDosenResponseDTO getJadwalPribadi(String nidn) {
        return getJadwalPribadi(nidn, null, null);
    }

    public JadwalPribadiDosenResponseDTO getJadwalPribadi(
        String nidn,
        String requestedSemester,
        LocalDate tanggalMulai
    ) {
        if (nidn == null || nidn.isBlank()) {
            throw DosenException.badRequest("Identitas dosen tidak ditemukan. Silakan login ulang.");
        }
        String targetNidn = nidn.trim();
        Dosen dosen = dosenRepository.findByNomorIndukDosen(targetNidn)
            .orElseThrow(() -> DosenException.notFound("Data dosen dengan NIDN " + targetNidn + " tidak ditemukan."));
        String nidnDosen = dosen.getNomorIndukDosen();

        List<SemesterOptionDTO> daftarSemester = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        Optional<String> latestSemester;
        if (!daftarSemester.isEmpty()) {
            latestSemester = Optional.of(daftarSemester.get(0).kode());
        } else {
            latestSemester = resolveActiveSemesterCode();
        }

        Optional<String> selectedSemester;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            selectedSemester = Optional.of(requestedSemester.trim());
        } else {
            selectedSemester = latestSemester;
        }

        if (selectedSemester.isEmpty()) {
            return new JadwalPribadiDosenResponseDTO(
                null,
                DosenDashboardService.formatSemesterLabel(null),
                true,
                daftarSemester,
                null,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
            );
        }
        String semester = selectedSemester.get();

        boolean isSemesterTerbaru;
        if (latestSemester.isEmpty()) {
            isSemesterTerbaru = true;
        } else {
            isSemesterTerbaru = latestSemester.get().equals(semester);
        }

        List<Kelas> classes = new ArrayList<>(kelasRepository.findKelasDosenPadaSemester(nidnDosen, semester));
        classes.sort(
            Comparator.comparing((Kelas k) -> resolveKodeMatkul(k))
                .thenComparing(k -> k.getKodeKelas() != null ? k.getKodeKelas() : "")
        );
        List<Integer> kelasIds = classes.stream().map(Kelas::getIdKelas).toList();

        KalenderPekananDTO kalenderPekanan = buildKalenderPekanan(
            nidnDosen, semester, isSemesterTerbaru, kelasIds, tanggalMulai, LocalDate.now()
        );

        // Pengawasan ujian tidak bergantung pada kelas: dosen tanpa kelas tetap dapat menjadi pengawas.
        return new JadwalPribadiDosenResponseDTO(
            semester,
            DosenDashboardService.formatSemesterLabel(semester),
            isSemesterTerbaru,
            daftarSemester,
            kalenderPekanan,
            classes.isEmpty() ? Collections.emptyList() : buildJadwalRutin(nidnDosen, classes, kelasIds),
            buildJadwalUjian(nidnDosen, semester),
            classes.isEmpty() ? Collections.emptyList() : buildJadwalPresentasi(kelasIds)
        );
    }

    private KalenderPekananDTO buildKalenderPekanan(
        String nidnDosen,
        String semester,
        boolean isSemesterTerbaru,
        List<Integer> kelasIds,
        LocalDate requestedDate,
        LocalDate hariIni
    ) {
        KalenderPekanHelper.RentangUjianSemester rentangUjian = KalenderPekanHelper.bangunRentangUjian(
            ujianRepository.findRentangTanggalUjianBySemester(semester)
        );
        LocalDate earliestEvent = isSemesterTerbaru || requestedDate != null
            ? null
            : KalenderPekanHelper.earliestDate(
                rentangUjian.tanggalUjianTerawal().orElse(null),
                presentasiRepository.findEarliestTanggalBySemester(semester)
            );

        LocalDate monday = KalenderPekanHelper.tentukanSeninPekan(
            requestedDate, isSemesterTerbaru, earliestEvent, hariIni
        );
        LocalDate friday = monday.plusDays(KalenderPekanHelper.JUMLAH_HARI_KERJA - 1);
        KalenderPekanHelper.InfoPekan infoPekan = rentangUjian.klasifikasiPekan(monday);

        List<AgendaPekananItemDTO> agenda = new ArrayList<>();
        if (!infoPekan.isPekanUjian()) {
            List<Kuliah> kuliahSemester = kuliahRepository.findByDosenIdsAndSemesterWithDetails(
                List.of(nidnDosen), semester
            );
            for (Kuliah kul : kuliahSemester) {
                if (kul.getHari() == null || kul.getHari() < 1 || kul.getHari() > KalenderPekanHelper.JUMLAH_HARI_KERJA) {
                    continue;
                }
                LocalDate tanggalKuliah = monday.plusDays(kul.getHari() - 1);
                MataKuliah mk = kul.getKelas().getMataKuliahBuka().getMatakuliah();
                String tipe = kul.getTipePertemuan() != null ? kul.getTipePertemuan().trim() : "KULIAH";
                agenda.add(new AgendaPekananItemDTO(
                    "KULIAH",
                    tipe,
                    tanggalKuliah.toString(),
                    kul.getHari().intValue(),
                    formatTime(kul.getJamMulai()),
                    formatTime(kul.getJamSelesai()),
                    mk.getIdMatkul(),
                    mk.getNama(),
                    "Kelas " + kul.getKelas().getKodeKelas(),
                    kul.getRuangan() != null ? kul.getRuangan().trim() : "-",
                    kul.getKelas().getIdKelas()
                ));
            }
        } else {
            List<PengawasUjian> pengawasWeek = pengawasUjianRepository
                .findBySemesterAndTanggalBetweenAndDosenIdsWithDetails(semester, monday, friday, List.of(nidnDosen));
            for (PengawasUjian pu : pengawasWeek) {
                Ujian u = pu.getUjian();
                if (u == null || u.getTanggal() == null) {
                    continue;
                }
                MataKuliah mk = u.getMataKuliahBuka().getMatakuliah();
                agenda.add(new AgendaPekananItemDTO(
                    "UJIAN",
                    u.getJenisUjian(),
                    u.getTanggal().toString(),
                    u.getTanggal().getDayOfWeek().getValue(),
                    formatTime(u.getJamMulai()),
                    formatTime(u.getJamSelesai()),
                    mk.getIdMatkul(),
                    mk.getNama(),
                    "Mengawas " + u.getJenisUjian(),
                    u.getRuangan() != null ? u.getRuangan().trim() : "-",
                    u.getIdUjian()
                ));
            }
        }

        if (!kelasIds.isEmpty()) {
            List<Presentasi> presentasiWeek = presentasiRepository
                .findBySemesterAndTanggalBetweenAndKelasIdsWithDetails(semester, monday, friday, kelasIds);
            for (Presentasi p : presentasiWeek) {
                if (p.getTanggal() == null || p.getKelompok() == null) {
                    continue;
                }
                Kelompok kel = p.getKelompok();
                MataKuliah mk = kel.getKelas().getMataKuliahBuka().getMatakuliah();
                agenda.add(new AgendaPekananItemDTO(
                    "PRESENTASI",
                    "PRESENTASI",
                    p.getTanggal().toString(),
                    p.getTanggal().getDayOfWeek().getValue(),
                    formatTime(p.getJamMulai()),
                    formatTime(p.getJamSelesai()),
                    mk.getIdMatkul(),
                    mk.getNama(),
                    "Kelompok " + kel.getNoKelompok(),
                    p.getRuangan() != null ? p.getRuangan().trim() : "-",
                    p.getIdPresentasi()
                ));
            }
        }

        agenda.sort(
            Comparator.comparing(AgendaPekananItemDTO::tanggal)
                .thenComparing(AgendaPekananItemDTO::jamMulai)
                .thenComparing(AgendaPekananItemDTO::kategori)
        );

        return new KalenderPekananDTO(
            semester,
            SemesterAkademikResolver.formatSemesterDropdownLabel(semester),
            infoPekan.jenisPekan(),
            infoPekan.labelPekan(),
            monday.toString(),
            friday.toString(),
            KalenderPekanHelper.formatRentangLabel(monday, friday),
            monday.minusWeeks(1).toString(),
            monday.plusWeeks(1).toString(),
            rentangUjian.utsStartDateStr(),
            rentangUjian.uasStartDateStr(),
            KalenderPekanHelper.buatDaftarHari(monday),
            agenda
        );
    }

    /** Semester aktif = semester terbaru pada mata kuliah yang dibuka (sama dengan halaman admin dan mahasiswa). */
    private Optional<String> resolveActiveSemesterCode() {
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(code -> !code.isEmpty());
    }

    private List<JadwalRutinItemDTO> buildJadwalRutin(String nidn, List<Kelas> classes, List<Integer> kelasIds) {
        Map<Integer, List<MahasiswaSederhanaDTO>> studentsByKelas = loadStudentsByKelas(kelasIds);

        List<JadwalRutinItemDTO> result = new ArrayList<>();
        for (Kelas kelas : classes) {
            List<Kuliah> kuliahList = new ArrayList<>(
                kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(kelas.getIdKelas(), nidn)
            );
            if (kuliahList.isEmpty()) {
                // Penanggung jawab atau koordinator yang tidak mengajar sendiri melihat jadwal kuliah kelasnya.
                kuliahList = new ArrayList<>(kuliahRepository.findByKelas_IdKelas(kelas.getIdKelas()));
            }
            kuliahList.sort(
                Comparator.comparing((Kuliah k) -> k.getHari() != null ? k.getHari() : 0)
                    .thenComparing(Kuliah::getJamMulai, Comparator.nullsLast(Comparator.naturalOrder()))
            );

            List<MahasiswaSederhanaDTO> students = studentsByKelas.getOrDefault(
                kelas.getIdKelas(), Collections.emptyList()
            );
            MataKuliah mk = kelas.getMataKuliahBuka().getMatakuliah();

            result.add(new JadwalRutinItemDTO(
                kelas.getIdKelas(),
                mk.getIdMatkul(),
                mk.getNama(),
                "Kelas " + kelas.getKodeKelas(),
                buildJadwalRingkas(kuliahList),
                buildRuangan(kuliahList),
                students.size(),
                students
            ));
        }
        return result;
    }

    private Map<Integer, List<MahasiswaSederhanaDTO>> loadStudentsByKelas(List<Integer> kelasIds) {
        Map<Integer, Map<String, MahasiswaSederhanaDTO>> grouped = new HashMap<>();
        for (PesertaKelas pk : pesertaKelasRepository.findByKelasIdsWithMahasiswa(kelasIds)) {
            if (pk.getKelas() == null || pk.getMahasiswa() == null) {
                continue;
            }
            String npm = pk.getMahasiswa().getNpm();
            grouped
                .computeIfAbsent(pk.getKelas().getIdKelas(), id -> new TreeMap<>())
                .put(npm, new MahasiswaSederhanaDTO(npm, pk.getMahasiswa().getNama()));
        }

        Map<Integer, List<MahasiswaSederhanaDTO>> result = new HashMap<>();
        grouped.forEach((idKelas, byNpm) -> result.put(idKelas, List.copyOf(byNpm.values())));
        return result;
    }

    static String buildJadwalRingkas(List<Kuliah> kuliahList) {
        Map<String, TreeSet<Integer>> daysByTime = new LinkedHashMap<>();
        for (Kuliah kuliah : kuliahList) {
            if (kuliah.getHari() == null || kuliah.getJamMulai() == null || kuliah.getJamSelesai() == null) {
                continue;
            }
            String timeKey = formatTime(kuliah.getJamMulai()) + " - " + formatTime(kuliah.getJamSelesai());
            daysByTime.computeIfAbsent(timeKey, k -> new TreeSet<>()).add(kuliah.getHari().intValue());
        }
        if (daysByTime.isEmpty()) {
            return "Jadwal belum ditetapkan";
        }

        List<Map.Entry<String, TreeSet<Integer>>> entries = new ArrayList<>(daysByTime.entrySet());
        entries.sort(
            Comparator.comparing((Map.Entry<String, TreeSet<Integer>> e) -> e.getValue().first())
                .thenComparing(Map.Entry::getKey)
        );

        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, TreeSet<Integer>> entry : entries) {
            List<String> dayNames = new ArrayList<>();
            for (Integer day : entry.getValue()) {
                dayNames.add(namaHari(day));
            }
            parts.add(String.join(", ", dayNames) + " (" + entry.getKey() + ")");
        }
        return String.join("; ", parts);
    }

    static String buildRuangan(List<Kuliah> kuliahList) {
        Set<String> rooms = new LinkedHashSet<>();
        for (Kuliah kuliah : kuliahList) {
            String room = kuliah.getRuangan();
            if (room != null && !room.isBlank() && !"-".equals(room.trim())) {
                rooms.add(room.trim());
            }
        }
        return rooms.isEmpty() ? "-" : String.join(", ", rooms);
    }

    private String resolveKodeMatkul(Kelas kelas) {
        return kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul();
    }

    private List<JadwalUjianItemDTO> buildJadwalUjian(String nidn, String semester) {
        List<JadwalUjianItemDTO> result = new ArrayList<>();
        for (PengawasUjian pengawas : pengawasUjianRepository.findByDosenAndSemesterWithDetails(nidn, semester)) {
            Ujian ujian = pengawas.getUjian();
            if (ujian == null) {
                continue;
            }
            MataKuliah mk = ujian.getMataKuliahBuka().getMatakuliah();
            result.add(new JadwalUjianItemDTO(
                ujian.getIdUjian(),
                ujian.getJenisUjian(),
                ujian.getTanggal().toString(),
                formatTime(ujian.getJamMulai()),
                formatTime(ujian.getJamSelesai()),
                mk.getIdMatkul(),
                mk.getNama(),
                ujian.getRuangan()
            ));
        }
        result.sort(
            Comparator.comparing(JadwalUjianItemDTO::tanggal)
                .thenComparing(JadwalUjianItemDTO::waktuMulai)
        );
        return result;
    }

    private List<JadwalPresentasiItemDTO> buildJadwalPresentasi(List<Integer> kelasIds) {
        List<Presentasi> presentasiList = presentasiRepository.findByKelasIdsWithDetails(kelasIds);
        if (presentasiList.isEmpty()) {
            return Collections.emptyList();
        }

        List<Integer> kelompokIds = presentasiList.stream()
            .map(p -> p.getKelompok().getIdKelompok())
            .distinct()
            .toList();

        Map<Integer, List<MahasiswaSederhanaDTO>> anggotaByKelompok = new HashMap<>();
        for (AnggotaKelompok ak : anggotaKelompokRepository.findByKelompokIdsWithMahasiswa(kelompokIds)) {
            if (ak.getKelompok() == null || ak.getMahasiswa() == null) {
                continue;
            }
            anggotaByKelompok
                .computeIfAbsent(ak.getKelompok().getIdKelompok(), id -> new ArrayList<>())
                .add(new MahasiswaSederhanaDTO(ak.getMahasiswa().getNpm(), ak.getMahasiswa().getNama()));
        }

        List<JadwalPresentasiItemDTO> result = new ArrayList<>();
        for (Presentasi p : presentasiList) {
            Kelompok kelompok = p.getKelompok();
            MataKuliah mk = kelompok.getKelas().getMataKuliahBuka().getMatakuliah();
            List<MahasiswaSederhanaDTO> anggota = new ArrayList<>(
                anggotaByKelompok.getOrDefault(kelompok.getIdKelompok(), Collections.emptyList())
            );
            anggota.sort(Comparator.comparing(MahasiswaSederhanaDTO::npm));

            result.add(new JadwalPresentasiItemDTO(
                p.getIdPresentasi(),
                p.getTanggal().toString(),
                formatTime(p.getJamMulai()),
                formatTime(p.getJamSelesai()),
                mk.getIdMatkul(),
                mk.getNama(),
                "Kelompok " + kelompok.getNoKelompok(),
                kelompok.getTopik(),
                p.getRuangan(),
                anggota
            ));
        }
        sortPresentasi(result);
        return result;
    }

    private static void sortPresentasi(List<JadwalPresentasiItemDTO> list) {
        list.sort(
            Comparator.comparing(JadwalPresentasiItemDTO::tanggal)
                .thenComparing(JadwalPresentasiItemDTO::waktuMulai)
        );
    }

    private static String formatTime(LocalTime time) {
        return time != null ? time.format(TIME_FMT) : "";
    }

    private static String namaHari(int hari) {
        return hari >= 1 && hari <= 7 ? NAMA_HARI[hari] : "-";
    }
}
