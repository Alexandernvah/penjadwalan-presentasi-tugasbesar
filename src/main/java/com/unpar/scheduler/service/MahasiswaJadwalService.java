package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.kalender.AgendaPekananItemDTO;
import com.unpar.scheduler.dto.kalender.KalenderPekananDTO;
import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
import com.unpar.scheduler.dto.mahasiswa.AnggotaKelompokItemDTO;
import com.unpar.scheduler.dto.mahasiswa.JadwalPresentasiMahasiswaDTO;
import com.unpar.scheduler.dto.mahasiswa.MahasiswaJadwalResponseDTO;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.model.entity.Presentasi;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import com.unpar.scheduler.repository.UjianRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

// Menyusun daftar lengkap jadwal presentasi mahasiswa pada semester aktif beserta status dan anggota kelompoknya.
@Service
@Transactional(readOnly = true)
public class MahasiswaJadwalService {

    static final String KODE_HARI_INI = "HARI_INI";
    static final String KODE_AKAN_DATANG = "AKAN_DATANG";
    static final String KODE_SELESAI = "SELESAI";

    static final String LABEL_HARI_INI = "Hari Ini";
    static final String LABEL_AKAN_DATANG = "Akan Datang";
    static final String LABEL_SELESAI = "Selesai";

    private static final DateTimeFormatter JAM_MENIT_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] NAMA_HARI = {
        "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    };
    private static final String[] NAMA_BULAN = {
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    };

    private static final Comparator<Presentasi> URUTAN_KRONOLOGIS = Comparator
        .comparing(Presentasi::getTanggal)
        .thenComparing(Presentasi::getJamMulai, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(Presentasi::getIdPresentasi, Comparator.nullsLast(Comparator.naturalOrder()));

    private final SemesterAkademikResolver semesterAkademikResolver;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final PresentasiRepository presentasiRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final NamaDosenPengajarResolver namaDosenPengajarResolver;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;

    public MahasiswaJadwalService(
        SemesterAkademikResolver semesterAkademikResolver,
        PesertaKelasRepository pesertaKelasRepository,
        PresentasiRepository presentasiRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        NamaDosenPengajarResolver namaDosenPengajarResolver,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        KuliahRepository kuliahRepository,
        UjianRepository ujianRepository
    ) {
        this.semesterAkademikResolver = semesterAkademikResolver;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.presentasiRepository = presentasiRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.namaDosenPengajarResolver = namaDosenPengajarResolver;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
    }

    public MahasiswaJadwalResponseDTO getJadwal(Mahasiswa mahasiswa, LocalDate hariIni) {
        return getJadwal(mahasiswa, null, null, hariIni);
    }

    public MahasiswaJadwalResponseDTO getJadwal(
        Mahasiswa mahasiswa,
        String requestedSemester,
        LocalDate tanggalMulai,
        LocalDate hariIni
    ) {
        String npmBersih = mahasiswa.getNpm().trim();
        List<SemesterOptionDTO> daftarSemester = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        Optional<String> latestSemester;
        if (!daftarSemester.isEmpty()) {
            latestSemester = Optional.of(daftarSemester.get(0).kode());
        } else {
            Optional<String> semesterAktif = semesterAkademikResolver.resolveActiveSemester();
            if (semesterAktif.isPresent()) {
                latestSemester = semesterAktif;
            } else {
                latestSemester = semesterAkademikResolver.resolveActiveSemesterForMahasiswa(npmBersih);
            }
        }

        Optional<String> semesterOpt;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            semesterOpt = Optional.of(requestedSemester.trim());
        } else {
            semesterOpt = latestSemester;
        }

        String semesterLabel = SemesterAkademikResolver.formatSemesterLabel(semesterOpt.orElse(null));
        if (semesterOpt.isEmpty()) {
            return new MahasiswaJadwalResponseDTO(
                mahasiswa.getNama(), npmBersih, null, semesterLabel, true, daftarSemester, null, List.of()
            );
        }

        String semester = semesterOpt.get();
        boolean isSemesterTerbaru;
        if (latestSemester.isEmpty()) {
            isSemesterTerbaru = true;
        } else {
            isSemesterTerbaru = latestSemester.get().equals(semester);
        }
        List<PesertaKelas> pesertaList = pesertaKelasRepository.findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semester);
        List<Integer> kelasIds = pesertaList.stream()
            .filter(pk -> pk.getKelas() != null)
            .map(pk -> pk.getKelas().getIdKelas())
            .distinct()
            .toList();

        KalenderPekananDTO kalenderPekanan = buildKalenderPekanan(
            mahasiswa.getNpm(), semester, isSemesterTerbaru, kelasIds, tanggalMulai, hariIni
        );

        if (pesertaList.isEmpty()) {
            return new MahasiswaJadwalResponseDTO(
                mahasiswa.getNama(), npmBersih, semester, semesterLabel, isSemesterTerbaru,
                daftarSemester, kalenderPekanan, List.of()
            );
        }

        List<Presentasi> presentasiTerurut = presentasiRepository
            .findByMahasiswaNpmAndSemester(mahasiswa.getNpm(), semester).stream()
            .sorted(URUTAN_KRONOLOGIS)
            .toList();

        List<JadwalPresentasiMahasiswaDTO> daftarJadwal = susunDaftarJadwal(presentasiTerurut, npmBersih, hariIni);

        return new MahasiswaJadwalResponseDTO(
            mahasiswa.getNama(), npmBersih, semester, semesterLabel, isSemesterTerbaru,
            daftarSemester, kalenderPekanan, daftarJadwal
        );
    }

    private KalenderPekananDTO buildKalenderPekanan(
        String npm,
        String semester,
        boolean isSemesterTerbaru,
        List<Integer> kelasIds,
        LocalDate requestedDate,
        LocalDate hariIni
    ) {
        KalenderPekanHelper.RentangUjianSemester rentangUjian = KalenderPekanHelper.bangunRentangUjian(
            ujianRepository.findRentangTanggalUjianBySemester(semester)
        );
        LocalDate earliestEvent;
        if (isSemesterTerbaru || requestedDate != null) {
            earliestEvent = null;
        } else {
            earliestEvent = KalenderPekanHelper.earliestDate(
                rentangUjian.tanggalUjianTerawal().orElse(null),
                presentasiRepository.findEarliestTanggalBySemester(semester)
            );
        }
        LocalDate monday = KalenderPekanHelper.tentukanSeninPekan(
            requestedDate, isSemesterTerbaru, earliestEvent, hariIni
        );
        LocalDate friday = monday.plusDays(KalenderPekanHelper.JUMLAH_HARI_KERJA - 1);
        KalenderPekanHelper.InfoPekan infoPekan = rentangUjian.klasifikasiPekan(monday);

        List<AgendaPekananItemDTO> agenda = new ArrayList<>();
        if (!kelasIds.isEmpty()) {
            if (!infoPekan.isPekanUjian()) {
                List<Kuliah> kuliahList = kuliahRepository.findByKelasIdsAndSemesterWithDetails(kelasIds, semester);
                for (Kuliah kul : kuliahList) {
                    if (kul.getHari() == null || kul.getHari() < 1 || kul.getHari() > KalenderPekanHelper.JUMLAH_HARI_KERJA) {
                        continue;
                    }
                    LocalDate tanggalKuliah = monday.plusDays(kul.getHari() - 1);
                    MataKuliah mk = kul.getKelas().getMataKuliahBuka().getMatakuliah();
                    String tipe;
                    if (kul.getTipePertemuan() == null) {
                        tipe = "KULIAH";
                    } else {
                        tipe = kul.getTipePertemuan().trim();
                    }
                    String ruanganKuliah;
                    if (kul.getRuangan() == null) {
                        ruanganKuliah = "-";
                    } else {
                        ruanganKuliah = kul.getRuangan().trim();
                    }
                    agenda.add(new AgendaPekananItemDTO(
                        "KULIAH",
                        tipe,
                        tanggalKuliah.toString(),
                        kul.getHari().intValue(),
                        formatJam(kul.getJamMulai()),
                        formatJam(kul.getJamSelesai()),
                        mk.getIdMatkul(),
                        mk.getNama(),
                        "Kelas " + kul.getKelas().getKodeKelas(),
                        ruanganKuliah,
                        kul.getKelas().getIdKelas()
                    ));
                }
            } else {
                List<Ujian> ujianList = ujianRepository.findBySemesterAndTanggalBetweenForMahasiswaNpm(
                    semester, monday, friday, npm
                );
                for (Ujian u : ujianList) {
                    if (u.getTanggal() == null) {
                        continue;
                    }
                    MataKuliah mk = u.getMataKuliahBuka().getMatakuliah();
                    String ruanganUjian;
                    if (u.getRuangan() == null) {
                        ruanganUjian = "-";
                    } else {
                        ruanganUjian = u.getRuangan().trim();
                    }
                    agenda.add(new AgendaPekananItemDTO(
                        "UJIAN",
                        u.getJenisUjian(),
                        u.getTanggal().toString(),
                        u.getTanggal().getDayOfWeek().getValue(),
                        formatJam(u.getJamMulai()),
                        formatJam(u.getJamSelesai()),
                        mk.getIdMatkul(),
                        mk.getNama(),
                        "Ujian " + u.getJenisUjian(),
                        ruanganUjian,
                        u.getIdUjian()
                    ));
                }
            }

            List<Presentasi> presentasiWeek = presentasiRepository
                .findBySemesterAndTanggalBetweenAndMahasiswaNpm(semester, monday, friday, npm);
            for (Presentasi p : presentasiWeek) {
                if (p.getTanggal() == null || p.getKelompok() == null) {
                    continue;
                }
                Kelompok kel = p.getKelompok();
                MataKuliah mk = kel.getKelas().getMataKuliahBuka().getMatakuliah();
                String ruanganPresentasi;
                if (p.getRuangan() == null) {
                    ruanganPresentasi = "-";
                } else {
                    ruanganPresentasi = p.getRuangan().trim();
                }
                agenda.add(new AgendaPekananItemDTO(
                    "PRESENTASI",
                    "PRESENTASI",
                    p.getTanggal().toString(),
                    p.getTanggal().getDayOfWeek().getValue(),
                    formatJam(p.getJamMulai()),
                    formatJam(p.getJamSelesai()),
                    mk.getIdMatkul(),
                    mk.getNama(),
                    "Kelompok " + kel.getNoKelompok(),
                    ruanganPresentasi,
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

    private List<JadwalPresentasiMahasiswaDTO> susunDaftarJadwal(
        List<Presentasi> presentasiList,
        String npmAktif,
        LocalDate hariIni
    ) {
        if (presentasiList.isEmpty()) {
            return List.of();
        }

        List<Kelas> kelasTerjadwal = presentasiList.stream()
            .map(p -> p.getKelompok().getKelas())
            .toList();
        Map<Integer, String> dosenPerKelas = namaDosenPengajarResolver.resolve(kelasTerjadwal);

        List<Integer> kelompokIds = presentasiList.stream()
            .map(p -> p.getKelompok().getIdKelompok())
            .toList();
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompok = anggotaKelompokRepository
            .findByKelompokIdsWithMahasiswa(kelompokIds).stream()
            .collect(Collectors.groupingBy(ak -> ak.getKelompok().getIdKelompok()));

        return presentasiList.stream()
            .map(p -> toJadwalDto(p, npmAktif, hariIni, dosenPerKelas, anggotaByKelompok))
            .toList();
    }

    private JadwalPresentasiMahasiswaDTO toJadwalDto(
        Presentasi presentasi,
        String npmAktif,
        LocalDate hariIni,
        Map<Integer, String> dosenPerKelas,
        Map<Integer, List<AnggotaKelompok>> anggotaByKelompok
    ) {
        Kelompok kelompok = presentasi.getKelompok();
        Kelas kelas = kelompok.getKelas();
        MataKuliah mk = kelas.getMataKuliahBuka().getMatakuliah();
        LocalDate tanggal = presentasi.getTanggal();

        String waktuMulai = formatJam(presentasi.getJamMulai());
        String waktuSelesai = formatJam(presentasi.getJamSelesai());
        String statusKode = tentukanStatusKode(tanggal, hariIni);

        List<AnggotaKelompokItemDTO> daftarAnggota = anggotaByKelompok
            .getOrDefault(kelompok.getIdKelompok(), List.of()).stream()
            .map(ak -> {
                String npmAnggota = ak.getMahasiswa().getNpm().trim();
                return new AnggotaKelompokItemDTO(npmAnggota, ak.getMahasiswa().getNama(), npmAnggota.equals(npmAktif));
            })
            .sorted(Comparator
                .comparing(AnggotaKelompokItemDTO::isCurrentUser).reversed()
                .thenComparing(AnggotaKelompokItemDTO::nama, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(AnggotaKelompokItemDTO::npm))
            .toList();

        return new JadwalPresentasiMahasiswaDTO(
            presentasi.getIdPresentasi(),
            kelompok.getIdKelompok(),
            kelompok.getNoKelompok(),
            bersihkanNullable(kelompok.getTopik()),
            mk.getIdMatkul(),
            mk.getNama(),
            kelas.getKodeKelas(),
            dosenPerKelas.getOrDefault(kelas.getIdKelas(), NamaDosenPengajarResolver.TANPA_DOSEN),
            tanggal.toString(),
            formatHariTanggal(tanggal),
            String.format("%02d", tanggal.getDayOfMonth()),
            formatBulanTahunUppercase(tanggal),
            waktuMulai,
            waktuSelesai,
            waktuMulai + " - " + waktuSelesai + " WIB",
            bersihkanNullable(presentasi.getRuangan()),
            statusKode,
            tentukanStatusLabel(statusKode),
            daftarAnggota
        );
    }

    static String formatHariTanggal(LocalDate tanggal) {
        String hari = NAMA_HARI[tanggal.getDayOfWeek().getValue() - 1];
        String bulan = NAMA_BULAN[tanggal.getMonthValue() - 1];
        return hari + ", " + tanggal.getDayOfMonth() + " " + bulan + " " + tanggal.getYear();
    }

    static String formatBulanTahunUppercase(LocalDate tanggal) {
        String bulan = NAMA_BULAN[tanggal.getMonthValue() - 1].toUpperCase(Locale.ROOT);
        return bulan + " " + tanggal.getYear();
    }

    private static String formatJam(LocalTime waktu) {
        if (waktu == null) {
            return "-";
        }
        return waktu.format(JAM_MENIT_FMT);
    }

    private static String tentukanStatusKode(LocalDate tanggal, LocalDate hariIni) {
        if (tanggal.isEqual(hariIni)) {
            return KODE_HARI_INI;
        }
        if (tanggal.isAfter(hariIni)) {
            return KODE_AKAN_DATANG;
        }
        return KODE_SELESAI;
    }

    private static String tentukanStatusLabel(String statusKode) {
        return switch (statusKode) {
            case KODE_HARI_INI -> LABEL_HARI_INI;
            case KODE_AKAN_DATANG -> LABEL_AKAN_DATANG;
            default -> LABEL_SELESAI;
        };
    }

    private static String bersihkanNullable(String nilai) {
        if (nilai == null || nilai.isBlank()) {
            return null;
        }
        return nilai.trim();
    }
}
