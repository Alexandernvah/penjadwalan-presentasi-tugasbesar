package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.JadwalKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.JadwalMatriksAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianAdminDTO;
import com.unpar.scheduler.dto.admin.JadwalUjianRequestDTO;
import com.unpar.scheduler.dto.admin.BukaMataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.BukaMataKuliahRequestDTO;
import com.unpar.scheduler.dto.admin.KelasAdminDTO;
import com.unpar.scheduler.dto.admin.KelasRequestDTO;
import com.unpar.scheduler.dto.admin.KelasUbahRequestDTO;
import com.unpar.scheduler.dto.admin.MataKuliahBukaAdminDTO;
import com.unpar.scheduler.dto.admin.UbahMataKuliahBukaRequestDTO;
import com.unpar.scheduler.dto.admin.SlotMatriksAdminDTO;
import com.unpar.scheduler.dto.jadwalmengawas.DosenRingkasDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KelompokRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.UjianRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

@Service
@Transactional(readOnly = true)
public class AdminJadwalService {

    private static final int MAKS_KELAS_PER_MATKUL_BUKA = 26;


    private final MataKuliahRepository mataKuliahRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final DosenRepository dosenRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final KelompokRepository kelompokRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final SemesterAkademikResolver semesterAkademikResolver;

    public AdminJadwalService(
        MataKuliahRepository mataKuliahRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        DosenRepository dosenRepository,
        KelasRepository kelasRepository,
        KuliahRepository kuliahRepository,
        UjianRepository ujianRepository,
        PesertaKelasRepository pesertaKelasRepository,
        KelompokRepository kelompokRepository,
        PengawasUjianRepository pengawasUjianRepository,
        SemesterAkademikResolver semesterAkademikResolver
    ) {
        this.mataKuliahRepository = mataKuliahRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.dosenRepository = dosenRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.kelompokRepository = kelompokRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.semesterAkademikResolver = semesterAkademikResolver;
    }

    @Transactional
    public KelasAdminDTO tambahKelas(KelasRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String semester = AdminInputValidator.semesterWajib(request.semesterAkademik());
        String idMatkul = AdminInputValidator.kodeMatkulWajib(request.idMatkul());
        String nidKoordinator = AdminInputValidator.identitasWajib(request.nomorIndukKoordinator(), "Nomor induk koordinator");
        String kodeKelas = AdminInputValidator.kodeKelasWajib(request.kodeKelas());
        String nidPj = AdminInputValidator.identitasOpsional(request.nomorIndukPenanggungJawab(), "Nomor induk penanggung jawab");

        Dosen koordinator = cariDosenWajib(nidKoordinator, "Dosen koordinator");
        Dosen penanggungJawab = nidPj == null ? null : cariDosenWajib(nidPj, "Dosen penanggung jawab");
        MataKuliah matkul = upsertMataKuliah(idMatkul, request.namaMatkul(), request.sks());

        Optional<MataKuliahBuka> mkbLama = mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails(idMatkul, semester);
        MataKuliahBuka mkb;
        if (mkbLama.isPresent()) {
            mkb = mkbLama.get();
            if (kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCase(mkb.getIdMatkulBuka(), kodeKelas)) {
                throw AdminException.conflict(
                    "Kelas '" + kodeKelas + "' untuk mata kuliah " + idMatkul + " pada semester " + semester + " sudah terdaftar."
                );
            }
            if (!mkb.getKoordinator().getNomorIndukDosen().trim().equals(nidKoordinator)) {
                mkb.setKoordinator(koordinator);
                mkb = mataKuliahBukaRepository.save(mkb);
            }
        } else {
            mkb = mataKuliahBukaRepository.save(new MataKuliahBuka(null, matkul, semester, koordinator));
        }

        Kelas tersimpan = kelasRepository.save(new Kelas(null, mkb, kodeKelas, penanggungJawab));
        return toKelasDto(tersimpan);
    }

    /**
     * Membuka mata kuliah master pada satu semester sekaligus dengan sejumlah kelas.
     *
     * <p>Kode kelas dibuat otomatis (A, B, C, ...) dan melewati kode yang sudah dipakai bila mata kuliah ini
     * sudah dibuka pada semester tersebut. Pemegang kelas yang kosong diisi dosen koordinator. Semua kelas
     * disimpan dalam satu transaksi: bila salah satu dosen tidak ditemukan, tidak ada yang tersimpan.
     */
    @Transactional
    public BukaMataKuliahAdminDTO bukaMataKuliah(BukaMataKuliahRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String semester = AdminInputValidator.semesterWajib(request.semesterAkademik());
        String idMatkul = AdminInputValidator.kodeMatkulWajib(request.idMatkul());
        String nidKoordinator = AdminInputValidator.identitasWajib(request.nomorIndukKoordinator(), "Nomor induk koordinator");

        List<String> daftarPemegang = request.pemegangKelas();
        if (daftarPemegang == null || daftarPemegang.isEmpty()) {
            throw AdminException.badRequest("Jumlah kelas yang dibuka minimal 1.");
        }
        if (daftarPemegang.size() > MAKS_KELAS_PER_MATKUL_BUKA) {
            throw AdminException.badRequest("Jumlah kelas yang dibuka maksimal " + MAKS_KELAS_PER_MATKUL_BUKA + ".");
        }
        List<String> nidPemegang = new ArrayList<>();
        for (int i = 0; i < daftarPemegang.size(); i++) {
            nidPemegang.add(AdminInputValidator.identitasOpsional(
                daftarPemegang.get(i), "Nomor induk pemegang kelas ke-" + (i + 1)
            ));
        }

        MataKuliah matkul = mataKuliahRepository.findById(idMatkul)
            .orElseThrow(() -> AdminException.notFound(
                "Mata kuliah '" + idMatkul + "' belum terdaftar pada data master mata kuliah."
            ));
        Dosen koordinator = cariDosenWajib(nidKoordinator, "Dosen koordinator");
        Map<String, Dosen> dosenByNid = new HashMap<>();
        dosenByNid.put(nidKoordinator, koordinator);
        for (String nid : nidPemegang) {
            if (nid != null && !dosenByNid.containsKey(nid)) {
                dosenByNid.put(nid, cariDosenWajib(nid, "Dosen pemegang kelas"));
            }
        }

        Optional<MataKuliahBuka> mkbLama = mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails(idMatkul, semester);
        boolean baru = mkbLama.isEmpty();
        MataKuliahBuka mkb;
        Set<String> kodeTerpakai = new HashSet<>();
        if (baru) {
            mkb = mataKuliahBukaRepository.save(new MataKuliahBuka(null, matkul, semester, koordinator));
        } else {
            mkb = mkbLama.get();
            kodeTerpakai.addAll(kelasRepository.findKodeKelasByIdMatkulBuka(mkb.getIdMatkulBuka()));
            if (!mkb.getKoordinator().getNomorIndukDosen().trim().equals(nidKoordinator)) {
                mkb.setKoordinator(koordinator);
                mkb = mataKuliahBukaRepository.save(mkb);
            }
        }

        List<String> kodeBaru = kodeKelasBerikutnya(kodeTerpakai, daftarPemegang.size());
        if (kodeBaru.size() < daftarPemegang.size()) {
            throw AdminException.conflict(
                "Kode kelas A-Z untuk mata kuliah " + idMatkul + " pada semester " + semester
                    + " tidak cukup untuk membuka " + daftarPemegang.size() + " kelas lagi."
            );
        }

        List<KelasAdminDTO> hasil = new ArrayList<>();
        for (int i = 0; i < kodeBaru.size(); i++) {
            String nid = nidPemegang.get(i);
            Dosen pemegang = nid == null ? koordinator : dosenByNid.get(nid);
            hasil.add(toKelasDto(kelasRepository.save(new Kelas(null, mkb, kodeBaru.get(i), pemegang))));
        }

        return new BukaMataKuliahAdminDTO(
            mkb.getIdMatkulBuka(),
            semester,
            idMatkul,
            matkul.getNama(),
            nidKoordinator,
            mkb.getKoordinator().getNama(),
            baru,
            hasil
        );
    }

    /** Mengambil {@code jumlah} kode huruf berikutnya (A..Z) yang belum dipakai. Hasil bisa kurang bila huruf habis. */
    static List<String> kodeKelasBerikutnya(Set<String> kodeTerpakai, int jumlah) {
        List<String> hasil = new ArrayList<>();
        for (char huruf = 'A'; huruf <= 'Z' && hasil.size() < jumlah; huruf++) {
            String kode = String.valueOf(huruf);
            if (!kodeTerpakai.contains(kode)) {
                hasil.add(kode);
            }
        }
        return hasil;
    }

    /** Mengganti dosen koordinator sebuah mata kuliah buka. Mata kuliah, semester, dan kelasnya tidak berubah. */
    @Transactional
    public MataKuliahBukaAdminDTO ubahMataKuliahBuka(Integer idMatkulBuka, UbahMataKuliahBukaRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        if (idMatkulBuka == null) {
            throw AdminException.badRequest("ID mata kuliah buka wajib diisi.");
        }
        MataKuliahBuka mkb = mataKuliahBukaRepository.findByIdWithDetails(idMatkulBuka)
            .orElseThrow(() -> AdminException.notFound(
                "Mata kuliah buka dengan ID " + idMatkulBuka + " tidak ditemukan."
            ));
        String nidKoordinator = AdminInputValidator.identitasWajib(request.nomorIndukKoordinator(), "Nomor induk koordinator");
        Dosen koordinator = cariDosenWajib(nidKoordinator, "Dosen koordinator");

        mkb.setKoordinator(koordinator);
        MataKuliahBuka tersimpan = mataKuliahBukaRepository.save(mkb);
        MataKuliah mk = tersimpan.getMatakuliah();
        return new MataKuliahBukaAdminDTO(
            tersimpan.getIdMatkulBuka(),
            tersimpan.getSemesterAkademik().trim(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            mk.getSks() == null ? null : mk.getSks().intValue(),
            koordinator.getNomorIndukDosen().trim(),
            koordinator.getNama()
        );
    }

    /**
     * Mengubah kelas: hanya kode kelas dan pemegang kelas. Mata kuliah, semester, dan koordinator tidak disentuh
     * (koordinator diubah lewat {@link #ubahMataKuliahBuka}). Pemegang kelas kosong = dosen koordinator.
     */
    @Transactional
    public KelasAdminDTO ubahKelas(Integer idKelas, KelasUbahRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        if (idKelas == null) {
            throw AdminException.badRequest("ID kelas wajib diisi.");
        }
        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> AdminException.notFound("Kelas dengan ID " + idKelas + " tidak ditemukan."));

        String kodeKelas = AdminInputValidator.kodeKelasWajib(request.kodeKelas());
        String nidPj = AdminInputValidator.identitasOpsional(request.nomorIndukPenanggungJawab(), "Nomor induk pemegang kelas");

        MataKuliahBuka mkb = kelas.getMataKuliahBuka();
        Dosen penanggungJawab = nidPj == null ? mkb.getKoordinator() : cariDosenWajib(nidPj, "Dosen pemegang kelas");
        if (kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCaseAndIdKelasNot(
            mkb.getIdMatkulBuka(), kodeKelas, idKelas
        )) {
            throw AdminException.conflict(
                "Kelas '" + kodeKelas + "' untuk mata kuliah " + mkb.getMatakuliah().getIdMatkul().trim()
                    + " pada semester " + mkb.getSemesterAkademik().trim() + " sudah terdaftar."
            );
        }

        kelas.setKodeKelas(kodeKelas);
        kelas.setPenanggungJawab(penanggungJawab);
        return toKelasDto(kelasRepository.save(kelas));
    }

    private MataKuliah upsertMataKuliah(String idMatkul, String rawNama, Integer rawSks) {
        MataKuliah matkul = mataKuliahRepository.findById(idMatkul).orElse(null);
        if (matkul == null) {
            String nama = AdminInputValidator.teksWajib(rawNama, "Nama mata kuliah", 100);
            short sks = AdminInputValidator.sksWajib(rawSks);
            return mataKuliahRepository.save(new MataKuliah(idMatkul, nama, sks));
        }
        return sinkronkanMataKuliah(matkul, rawNama, rawSks);
    }

    private MataKuliah sinkronkanMataKuliah(MataKuliah matkul, String rawNama, Integer rawSks) {
        boolean changed = false;
        String namaBersih = AdminInputValidator.trimOrNull(rawNama);
        if (namaBersih != null) {
            String nama = AdminInputValidator.teksWajib(namaBersih, "Nama mata kuliah", 100);
            if (!nama.equals(matkul.getNama())) {
                matkul.setNama(nama);
                changed = true;
            }
        }
        if (rawSks != null) {
            short sks = AdminInputValidator.sksWajib(rawSks);
            if (matkul.getSks() == null || matkul.getSks() != sks) {
                matkul.setSks(sks);
                changed = true;
            }
        }
        return changed ? mataKuliahRepository.save(matkul) : matkul;
    }

    @Transactional
    public void hapusKelas(Integer idKelas) {
        if (idKelas == null) {
            throw AdminException.badRequest("ID kelas wajib diisi.");
        }
        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> AdminException.notFound("Kelas dengan ID " + idKelas + " tidak ditemukan."));

        List<String> keterkaitan = new ArrayList<>();
        if (pesertaKelasRepository.existsByKelas_IdKelas(idKelas)) {
            keterkaitan.add("peserta kelas");
        }
        if (kelompokRepository.existsByKelas_IdKelas(idKelas)) {
            keterkaitan.add("kelompok tugas besar");
        }
        if (!keterkaitan.isEmpty()) {
            throw AdminException.conflict(
                "Kelas '" + kelas.getKodeKelas().trim() + "' tidak dapat dihapus karena masih memiliki "
                    + String.join(" dan ", keterkaitan) + "."
            );
        }

        MataKuliahBuka mkb = kelas.getMataKuliahBuka();
        Integer idMatkulBuka = mkb.getIdMatkulBuka();
        boolean mkbMasihDipakai = kelasRepository.existsByMataKuliahBuka_IdMatkulBukaAndIdKelasNot(idMatkulBuka, idKelas)
            || ujianRepository.existsByMataKuliahBuka_IdMatkulBuka(idMatkulBuka);

        kuliahRepository.deleteByKelas_IdKelas(idKelas);
        kelasRepository.delete(kelas);
        if (!mkbMasihDipakai) {
            mataKuliahBukaRepository.delete(mkb);
        }
    }

    /**
     * Menghapus satu mata kuliah buka beserta seluruh isinya pada semester tersebut: kelas, jadwal kuliah,
     * jadwal ujian (dan pengawasnya), peserta kelas, kelompok tugas besar, dan presentasi. Data anak dihapus
     * oleh basis data lewat ON DELETE CASCADE yang didefinisikan di master.sql. Mata kuliah (master) tidak ikut terhapus.
     */
    @Transactional
    public void hapusMataKuliahBuka(Integer idMatkulBuka) {
        if (idMatkulBuka == null) {
            throw AdminException.badRequest("ID mata kuliah buka wajib diisi.");
        }
        MataKuliahBuka mkb = mataKuliahBukaRepository.findByIdWithDetails(idMatkulBuka)
            .orElseThrow(() -> AdminException.notFound(
                "Mata kuliah buka dengan ID " + idMatkulBuka + " tidak ditemukan."));
        mataKuliahBukaRepository.delete(mkb);
    }

    @Transactional
    public JadwalKuliahAdminDTO tambahJadwalKuliah(JadwalKuliahRequestDTO request) {
        IsianKuliah isian = validasiDanCekKonflikKuliah(request, null);
        Kuliah tersimpan = kuliahRepository.save(new Kuliah(
            null,
            isian.kelas(),
            isian.pengajar(),
            isian.hari(),
            isian.jamMulai(),
            isian.jamSelesai(),
            isian.ruangan(),
            isian.tipePertemuan()
        ));
        return toKuliahDto(tersimpan);
    }

    @Transactional
    public JadwalKuliahAdminDTO ubahJadwalKuliah(Integer idKuliah, JadwalKuliahRequestDTO request) {
        if (idKuliah == null) {
            throw AdminException.badRequest("ID jadwal kuliah wajib diisi.");
        }
        Kuliah kuliah = kuliahRepository.findByIdWithDetails(idKuliah)
            .orElseThrow(() -> AdminException.notFound("Jadwal kuliah dengan ID " + idKuliah + " tidak ditemukan."));

        // Edit hanya mengubah jadwalnya; memindahkan sesi ke kelas lain dilakukan dengan hapus lalu tambah baru.
        if (request != null && request.idKelas() != null && kuliah.getKelas() != null
            && !request.idKelas().equals(kuliah.getKelas().getIdKelas())) {
            throw AdminException.badRequest(
                "Kelas jadwal kuliah tidak dapat diubah. Hapus jadwal ini lalu tambahkan jadwal baru untuk kelas lain.");
        }

        IsianKuliah isian = validasiDanCekKonflikKuliah(request, idKuliah);
        kuliah.setKelas(isian.kelas());
        kuliah.setDosenPengajar(isian.pengajar());
        kuliah.setHari(isian.hari());
        kuliah.setJamMulai(isian.jamMulai());
        kuliah.setJamSelesai(isian.jamSelesai());
        kuliah.setRuangan(isian.ruangan());
        kuliah.setTipePertemuan(isian.tipePertemuan());
        return toKuliahDto(kuliahRepository.save(kuliah));
    }

    @Transactional
    public void hapusJadwalKuliah(Integer idKuliah) {
        if (idKuliah == null) {
            throw AdminException.badRequest("ID jadwal kuliah wajib diisi.");
        }
        Kuliah kuliah = kuliahRepository.findById(idKuliah)
            .orElseThrow(() -> AdminException.notFound("Jadwal kuliah dengan ID " + idKuliah + " tidak ditemukan."));
        kuliahRepository.delete(kuliah);
    }

    @Transactional
    public JadwalUjianAdminDTO tambahJadwalUjian(JadwalUjianRequestDTO request) {
        IsianUjian isian = validasiDanCekKonflikUjian(request, null, null);
        Ujian tersimpan = ujianRepository.save(new Ujian(
            null,
            isian.mkb(),
            isian.jenisUjian(),
            isian.tanggal(),
            isian.jamMulai(),
            isian.jamSelesai(),
            isian.ruangan()
        ));
        for (Dosen pengawas : isian.pengawas()) {
            pengawasUjianRepository.save(new PengawasUjian(tersimpan, pengawas));
        }
        return toUjianDto(tersimpan, isian.pengawas());
    }

    @Transactional
    public JadwalUjianAdminDTO ubahJadwalUjian(Integer idUjian, JadwalUjianRequestDTO request) {
        if (idUjian == null) {
            throw AdminException.badRequest("ID jadwal ujian wajib diisi.");
        }
        Ujian ujian = ujianRepository.findByIdWithDetails(idUjian)
            .orElseThrow(() -> AdminException.notFound("Jadwal ujian dengan ID " + idUjian + " tidak ditemukan."));

        IsianUjian isian = validasiDanCekKonflikUjian(request, idUjian, ujian.getMataKuliahBuka());
        ujian.setMataKuliahBuka(isian.mkb());
        ujian.setJenisUjian(isian.jenisUjian());
        ujian.setTanggal(isian.tanggal());
        ujian.setJamMulai(isian.jamMulai());
        ujian.setJamSelesai(isian.jamSelesai());
        ujian.setRuangan(isian.ruangan());
        Ujian tersimpan = ujianRepository.save(ujian);

        pengawasUjianRepository.deleteByUjian_IdUjian(idUjian);
        pengawasUjianRepository.flush();
        for (Dosen pengawas : isian.pengawas()) {
            pengawasUjianRepository.save(new PengawasUjian(tersimpan, pengawas));
        }
        return toUjianDto(tersimpan, isian.pengawas());
    }

    @Transactional
    public void hapusJadwalUjian(Integer idUjian) {
        if (idUjian == null) {
            throw AdminException.badRequest("ID jadwal ujian wajib diisi.");
        }
        Ujian ujian = ujianRepository.findById(idUjian)
            .orElseThrow(() -> AdminException.notFound("Jadwal ujian dengan ID " + idUjian + " tidak ditemukan."));
        pengawasUjianRepository.deleteByUjian_IdUjian(idUjian);
        ujianRepository.delete(ujian);
    }

    public JadwalMatriksAdminDTO matriks(String semesterParam, String jenisParam, Integer hariParam, LocalDate tanggalParam) {
        String semester = AdminInputValidator.trimOrNull(semesterParam) == null
            ? semesterAkademikResolver.resolveActiveSemester().orElse(null)
            : AdminInputValidator.semesterWajib(semesterParam);

        String jenis = normalisasiJenisMatriks(jenisParam);
        boolean modeKuliah = "KULIAH".equals(jenis);
        short hariKuliah = modeKuliah ? AdminInputValidator.hariWajib(hariParam == null ? 1 : hariParam) : 1;

        if (semester == null) {
            return new JadwalMatriksAdminDTO(
                null,
                jenis,
                modeKuliah ? (int) hariKuliah : null,
                tanggalParam == null ? null : tanggalParam.toString(),
                List.of(),
                List.of(),
                List.of()
            );
        }

        List<Kuliah> semuaKuliah = kuliahRepository.findBySemesterWithDetails(semester);
        List<Ujian> semuaUjian = ujianRepository.findBySemesterWithDetails(semester);
        List<String> daftarRuangan = kumpulkanRuanganTerurut(semuaKuliah, semuaUjian);

        if (modeKuliah) {
            List<SlotMatriksAdminDTO> daftarSlot = semuaKuliah.stream()
                .filter(ku -> ku.getHari() != null && ku.getHari() == hariKuliah)
                .sorted(Comparator
                    .comparing(Kuliah::getJamMulai)
                    .thenComparing(ku -> ku.getRuangan().trim(), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(ku -> ku.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul().trim())
                    .thenComparing(ku -> ku.getKelas().getKodeKelas().trim()))
                .map(AdminJadwalService::toSlotKuliah)
                .toList();

            return new JadwalMatriksAdminDTO(
                semester,
                jenis,
                (int) hariKuliah,
                null,
                List.of(),
                daftarRuangan,
                daftarSlot
            );
        }

        List<Ujian> ujianSesuaiJenis = semuaUjian.stream()
            .filter(u -> u.getJenisUjian() != null && u.getJenisUjian().trim().equalsIgnoreCase(jenis))
            .toList();

        List<LocalDate> tanggalUnik = ujianSesuaiJenis.stream()
            .map(Ujian::getTanggal)
            .distinct()
            .sorted()
            .toList();

        LocalDate tanggalAktif = tanggalParam != null
            ? tanggalParam
            : (tanggalUnik.isEmpty() ? null : tanggalUnik.get(0));
        Integer hariAktif = tanggalAktif == null ? null : tanggalAktif.getDayOfWeek().getValue();

        List<SlotMatriksAdminDTO> daftarSlot = tanggalAktif == null ? List.of() : ujianSesuaiJenis.stream()
            .filter(u -> tanggalAktif.equals(u.getTanggal()))
            .sorted(Comparator
                .comparing(Ujian::getJamMulai)
                .thenComparing(u -> u.getRuangan().trim(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(u -> u.getMataKuliahBuka().getMatakuliah().getIdMatkul().trim()))
            .map(AdminJadwalService::toSlotUjian)
            .toList();

        return new JadwalMatriksAdminDTO(
            semester,
            jenis,
            hariAktif,
            tanggalAktif == null ? null : tanggalAktif.toString(),
            tanggalUnik.stream().map(LocalDate::toString).toList(),
            daftarRuangan,
            daftarSlot
        );
    }

    private IsianKuliah validasiDanCekKonflikKuliah(JadwalKuliahRequestDTO request, Integer excludeIdKuliah) {
        AdminInputValidator.wajibBody(request);
        if (request.idKelas() == null) {
            throw AdminException.badRequest("Kelas wajib dipilih.");
        }
        Kelas kelas = kelasRepository.findByIdWithDetails(request.idKelas())
            .orElseThrow(() -> AdminException.notFound("Kelas dengan ID " + request.idKelas() + " tidak ditemukan."));

        String nidPengajar = AdminInputValidator.identitasWajib(request.nomorIndukPengajar(), "Nomor induk pengajar");
        Dosen pengajar = cariDosenWajib(nidPengajar, "Dosen pengajar");
        short hari = AdminInputValidator.hariWajib(request.hari());
        LocalTime jamMulai = AdminInputValidator.jamWajib(request.jamMulai(), "Jam mulai");
        LocalTime jamSelesai = AdminInputValidator.jamWajib(request.jamSelesai(), "Jam selesai");
        AdminInputValidator.pastikanRentangJamValid(jamMulai, jamSelesai);
        String ruangan = AdminInputValidator.teksWajib(request.ruangan(), "Ruangan", 20);
        String tipePertemuan = AdminInputValidator.teksWajib(request.tipePertemuan(), "Tipe pertemuan", 20);

        String semester = kelas.getMataKuliahBuka().getSemesterAkademik().trim();
        for (Kuliah ada : kuliahRepository.findBySemesterAndHariWithDetails(semester, hari)) {
            if (excludeIdKuliah != null && excludeIdKuliah.equals(ada.getIdKuliah())) {
                continue;
            }
            if (!AdminInputValidator.jamTumpangTindih(jamMulai, jamSelesai, ada.getJamMulai(), ada.getJamSelesai())) {
                continue;
            }

            String infoSesi = ada.getKelas().getMataKuliahBuka().getMatakuliah().getIdMatkul().trim()
                + " Kelas " + ada.getKelas().getKodeKelas().trim()
                + " (" + AdminInputValidator.formatJam(ada.getJamMulai()) + "-"
                + AdminInputValidator.formatJam(ada.getJamSelesai()) + ")";

            if (ada.getRuangan() != null && ada.getRuangan().trim().equalsIgnoreCase(ruangan)) {
                throw AdminException.conflict(
                    "Bentrok penggunaan ruangan '" + ruangan + "' pada hari "
                        + AdminInputValidator.namaHari(hari) + " dengan " + infoSesi + "."
                );
            }
            if (ada.getDosenPengajar().getNomorIndukDosen().trim().equals(nidPengajar)) {
                throw AdminException.conflict(
                    "Bentrok jadwal mengajar dosen '" + pengajar.getNama() + "' pada hari "
                        + AdminInputValidator.namaHari(hari) + " dengan " + infoSesi + "."
                );
            }
        }

        return new IsianKuliah(kelas, pengajar, hari, jamMulai, jamSelesai, ruangan, tipePertemuan);
    }

    private IsianUjian validasiDanCekKonflikUjian(
        JadwalUjianRequestDTO request,
        Integer excludeIdUjian,
        MataKuliahBuka fallbackMkb
    ) {
        AdminInputValidator.wajibBody(request);
        MataKuliahBuka mkb = resolveMataKuliahBuka(request, fallbackMkb);
        String jenisUjian = AdminInputValidator.jenisUjianWajib(request.jenisUjian());
        LocalDate tanggal = AdminInputValidator.tanggalWajib(request.tanggal(), "Tanggal ujian");
        LocalTime jamMulai = AdminInputValidator.jamWajib(request.jamMulai(), "Jam mulai");
        LocalTime jamSelesai = AdminInputValidator.jamWajib(request.jamSelesai(), "Jam selesai");
        AdminInputValidator.pastikanRentangJamValid(jamMulai, jamSelesai);
        String ruangan = AdminInputValidator.teksWajib(request.ruangan(), "Ruangan", 20);

        for (Ujian ada : ujianRepository.findByTanggalAndRuanganWithDetails(tanggal, ruangan)) {
            if (excludeIdUjian != null && excludeIdUjian.equals(ada.getIdUjian())) {
                continue;
            }
            if (AdminInputValidator.jamTumpangTindih(jamMulai, jamSelesai, ada.getJamMulai(), ada.getJamSelesai())) {
                String infoUjian = ada.getJenisUjian().trim() + " "
                    + ada.getMataKuliahBuka().getMatakuliah().getIdMatkul().trim()
                    + " (" + AdminInputValidator.formatJam(ada.getJamMulai()) + "-"
                    + AdminInputValidator.formatJam(ada.getJamSelesai()) + ")";
                throw AdminException.conflict(
                    "Bentrok penggunaan ruangan '" + ruangan + "' pada tanggal " + tanggal + " dengan " + infoUjian + "."
                );
            }
        }

        List<Dosen> pengawas = validasiDaftarPengawas(request.pengawas1(), request.pengawas2(), request.pengawas3());
        return new IsianUjian(mkb, jenisUjian, tanggal, jamMulai, jamSelesai, ruangan, pengawas);
    }

    private List<Dosen> validasiDaftarPengawas(String raw1, String raw2, String raw3) {
        String[] masukan = {raw1, raw2, raw3};
        Set<String> unik = new LinkedHashSet<>();
        List<Dosen> hasil = new ArrayList<>(3);

        for (int i = 0; i < masukan.length; i++) {
            String label = "Dosen pengawas " + (i + 1);
            String nid = AdminInputValidator.identitasOpsional(masukan[i], label);
            if (nid == null) {
                continue;
            }
            if (!unik.add(nid)) {
                throw AdminException.badRequest(
                    "Dosen pengawas dengan nomor induk '" + nid + "' tidak boleh dipilih lebih dari satu kali pada ujian yang sama."
                );
            }
            hasil.add(cariDosenWajib(nid, label));
        }
        return hasil;
    }

    private MataKuliahBuka resolveMataKuliahBuka(JadwalUjianRequestDTO request, MataKuliahBuka fallbackMkb) {
        if (request.idMatkulBuka() != null) {
            return mataKuliahBukaRepository.findByIdWithDetails(request.idMatkulBuka())
                .orElseThrow(() -> AdminException.notFound(
                    "Mata kuliah buka dengan ID " + request.idMatkulBuka() + " tidak ditemukan."
                ));
        }
        String semesterMentah = AdminInputValidator.trimOrNull(request.semesterAkademik());
        String idMatkulMentah = AdminInputValidator.trimOrNull(request.idMatkul());
        if (semesterMentah != null || idMatkulMentah != null) {
            String semester = AdminInputValidator.semesterWajib(semesterMentah);
            String idMatkul = AdminInputValidator.kodeMatkulWajib(idMatkulMentah);
            return mataKuliahBukaRepository.findByMatkulAndSemesterWithDetails(idMatkul, semester)
                .orElseThrow(() -> AdminException.notFound(
                    "Mata kuliah '" + idMatkul + "' belum dibuka pada semester " + semester + "."
                ));
        }
        if (fallbackMkb != null) {
            return fallbackMkb;
        }
        throw AdminException.badRequest("Semester akademik dan kode mata kuliah (atau ID mata kuliah buka) wajib diisi.");
    }

    private Dosen cariDosenWajib(String nid, String label) {
        return dosenRepository.findByNomorIndukDosen(nid)
            .or(() -> dosenRepository.findById(nid))
            .orElseThrow(() -> AdminException.notFound(label + " dengan nomor induk '" + nid + "' tidak ditemukan."));
    }

    private static String normalisasiJenisMatriks(String jenisParam) {
        String bersih = AdminInputValidator.trimOrNull(jenisParam);
        if (bersih == null) {
            return "KULIAH";
        }
        String kapital = bersih.toUpperCase(Locale.ROOT);
        if (!"KULIAH".equals(kapital) && !"UTS".equals(kapital) && !"UAS".equals(kapital)) {
            throw AdminException.badRequest("Jenis matriks harus bernilai KULIAH, UTS, atau UAS.");
        }
        return kapital;
    }

    private static List<String> kumpulkanRuanganTerurut(List<Kuliah> daftarKuliah, List<Ujian> daftarUjian) {
        Map<String, String> unik = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Kuliah ku : daftarKuliah) {
            String r = AdminInputValidator.trimOrNull(ku.getRuangan());
            if (r != null) {
                unik.putIfAbsent(r, r);
            }
        }
        for (Ujian u : daftarUjian) {
            String r = AdminInputValidator.trimOrNull(u.getRuangan());
            if (r != null) {
                unik.putIfAbsent(r, r);
            }
        }
        return List.copyOf(unik.values());
    }

    private static KelasAdminDTO toKelasDto(Kelas kelas) {
        MataKuliahBuka mkb = kelas.getMataKuliahBuka();
        MataKuliah mk = mkb.getMatakuliah();
        Dosen koordinator = mkb.getKoordinator();
        Dosen pj = kelas.getPenanggungJawab();
        return new KelasAdminDTO(
            kelas.getIdKelas(),
            mkb.getIdMatkulBuka(),
            mkb.getSemesterAkademik().trim(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            mk.getSks() == null ? null : (int) mk.getSks(),
            kelas.getKodeKelas().trim(),
            koordinator.getNomorIndukDosen().trim(),
            koordinator.getNama(),
            pj == null ? null : pj.getNomorIndukDosen().trim(),
            pj == null ? null : pj.getNama()
        );
    }

    private static JadwalKuliahAdminDTO toKuliahDto(Kuliah ku) {
        Kelas kelas = ku.getKelas();
        MataKuliahBuka mkb = kelas.getMataKuliahBuka();
        MataKuliah mk = mkb.getMatakuliah();
        Dosen pengajar = ku.getDosenPengajar();
        return new JadwalKuliahAdminDTO(
            ku.getIdKuliah(),
            kelas.getIdKelas(),
            mkb.getSemesterAkademik().trim(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            kelas.getKodeKelas().trim(),
            pengajar.getNomorIndukDosen().trim(),
            pengajar.getNama(),
            ku.getHari(),
            AdminInputValidator.formatJam(ku.getJamMulai()),
            AdminInputValidator.formatJam(ku.getJamSelesai()),
            ku.getRuangan().trim(),
            ku.getTipePertemuan().trim()
        );
    }

    private static JadwalUjianAdminDTO toUjianDto(Ujian u, List<Dosen> pengawas) {
        MataKuliahBuka mkb = u.getMataKuliahBuka();
        MataKuliah mk = mkb.getMatakuliah();
        List<DosenRingkasDTO> daftar = pengawas.stream()
            .map(d -> new DosenRingkasDTO(d.getNomorIndukDosen().trim(), d.getNama()))
            .toList();
        return new JadwalUjianAdminDTO(
            u.getIdUjian(),
            mkb.getIdMatkulBuka(),
            mkb.getSemesterAkademik().trim(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            u.getJenisUjian().trim(),
            u.getTanggal().toString(),
            AdminInputValidator.formatJam(u.getJamMulai()),
            AdminInputValidator.formatJam(u.getJamSelesai()),
            u.getRuangan().trim(),
            daftar.size() > 0 ? daftar.get(0).nidn() : null,
            daftar.size() > 0 ? daftar.get(0).nama() : null,
            daftar.size() > 1 ? daftar.get(1).nidn() : null,
            daftar.size() > 1 ? daftar.get(1).nama() : null,
            daftar.size() > 2 ? daftar.get(2).nidn() : null,
            daftar.size() > 2 ? daftar.get(2).nama() : null,
            daftar
        );
    }

    private static SlotMatriksAdminDTO toSlotKuliah(Kuliah ku) {
        Kelas k = ku.getKelas();
        MataKuliah mk = k.getMataKuliahBuka().getMatakuliah();
        return new SlotMatriksAdminDTO(
            ku.getIdKuliah(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            k.getKodeKelas().trim(),
            ku.getDosenPengajar().getNama(),
            ku.getHari(),
            null,
            AdminInputValidator.formatJam(ku.getJamMulai()),
            AdminInputValidator.formatJam(ku.getJamSelesai()),
            ku.getRuangan().trim(),
            ku.getTipePertemuan().trim(),
            null
        );
    }

    private static SlotMatriksAdminDTO toSlotUjian(Ujian u) {
        MataKuliah mk = u.getMataKuliahBuka().getMatakuliah();
        short hari = (short) u.getTanggal().getDayOfWeek().getValue();
        return new SlotMatriksAdminDTO(
            u.getIdUjian(),
            mk.getIdMatkul().trim(),
            mk.getNama(),
            null,
            null,
            hari,
            u.getTanggal().toString(),
            AdminInputValidator.formatJam(u.getJamMulai()),
            AdminInputValidator.formatJam(u.getJamSelesai()),
            u.getRuangan().trim(),
            null,
            u.getJenisUjian().trim()
        );
    }

    private record IsianKuliah(
        Kelas kelas,
        Dosen pengajar,
        short hari,
        LocalTime jamMulai,
        LocalTime jamSelesai,
        String ruangan,
        String tipePertemuan
    ) {
    }

    private record IsianUjian(
        MataKuliahBuka mkb,
        String jenisUjian,
        LocalDate tanggal,
        LocalTime jamMulai,
        LocalTime jamSelesai,
        String ruangan,
        List<Dosen> pengawas
    ) {
    }
}
