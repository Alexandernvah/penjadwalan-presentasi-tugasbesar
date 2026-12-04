package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.AdminSummaryDTO;
import com.unpar.scheduler.dto.admin.MasterDataPageDTO;
import com.unpar.scheduler.dto.jadwalmengawas.DosenRingkasDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.UjianRepository;
import com.unpar.scheduler.service.excel.ImportJenis;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Tampilan data master perkuliahan yang sudah tersimpan beserta ringkasan angka dan kesiapan semester aktif.
 */
@Service
@Transactional(readOnly = true)
public class AdminMasterDataService {

    public static final String STATUS_BELUM_DIINPUT = "BELUM_DIINPUT";
    public static final String STATUS_SEBAGIAN = "SEBAGIAN";
    public static final String STATUS_LENGKAP = "LENGKAP";

    private static final int UKURAN_DEFAULT = 10;
    private static final String PENGGUNAAN_TERPAKAI = "terpakai";
    private static final String PENGGUNAAN_BELUM_TERPAKAI = "belum-terpakai";
    private static final int UKURAN_MAKS = 100;
    private static final DateTimeFormatter FORMAT_JAM = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    /**
     * {@code kolomTampil} adalah urutan kolom utama pada DTO, sedangkan {@code kolomData} berurutan
     * sama dengan ekspresi {@code select} sehingga kunci primer dan field mentah ikut tersedia di tiap baris.
     */
    private record Spesifikasi(
        List<String> kolomTampil,
        List<String> kolomData,
        String select,
        String from,
        String cari,
        String kolomSemester,
        String urut
    ) {
    }

    private final EntityManager em;
    private final DosenRepository dosenRepository;
    private final MahasiswaRepository mahasiswaRepository;
    private final MataKuliahRepository mataKuliahRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final SemesterAkademikResolver semesterAkademikResolver;

    public AdminMasterDataService(
        EntityManager em,
        DosenRepository dosenRepository,
        MahasiswaRepository mahasiswaRepository,
        MataKuliahRepository mataKuliahRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        KelasRepository kelasRepository,
        KuliahRepository kuliahRepository,
        UjianRepository ujianRepository,
        PengawasUjianRepository pengawasUjianRepository,
        SemesterAkademikResolver semesterAkademikResolver
    ) {
        this.em = em;
        this.dosenRepository = dosenRepository;
        this.mahasiswaRepository = mahasiswaRepository;
        this.mataKuliahRepository = mataKuliahRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.semesterAkademikResolver = semesterAkademikResolver;
    }

    public AdminSummaryDTO ringkasan() {
        List<String> semester = mataKuliahBukaRepository.findDistinctSemester().stream()
            .map(String::trim)
            .distinct()
            .toList();
        String kodeSemesterAktif = semesterAkademikResolver.resolveActiveSemester().orElse(null);
        String labelSemesterAktif = SemesterAkademikResolver.formatSemesterLabel(kodeSemesterAktif);

        long kelasAktif = kodeSemesterAktif == null ? 0L : kelasRepository.countBySemester(kodeSemesterAktif);
        long kuliahAktif = kodeSemesterAktif == null ? 0L : kuliahRepository.countBySemester(kodeSemesterAktif);
        long ujianAktif = kodeSemesterAktif == null ? 0L : ujianRepository.countBySemester(kodeSemesterAktif);
        String statusJadwal = hitungStatusJadwal(kelasAktif, kuliahAktif, ujianAktif);

        return new AdminSummaryDTO(
            dosenRepository.count(),
            mahasiswaRepository.count(),
            mataKuliahRepository.count(),
            kelasRepository.count(),
            kuliahRepository.count(),
            ujianRepository.count(),
            semester,
            kodeSemesterAktif,
            labelSemesterAktif,
            kelasAktif,
            kuliahAktif,
            ujianAktif,
            statusJadwal
        );
    }

    public MasterDataPageDTO daftar(String kodeJenis, String semester, String kataKunci, int halaman, int ukuran) {
        return daftar(kodeJenis, semester, kataKunci, halaman, ukuran, null);
    }

    /**
     * @param penggunaan hanya berlaku untuk daftar {@code mata-kuliah}: {@code terpakai} = pernah dibuka pada suatu
     *                   semester, {@code belum-terpakai} = belum pernah dibuka (aman dihapus); kosong = semua.
     */
    public MasterDataPageDTO daftar(String kodeJenis, String semester, String kataKunci, int halaman, int ukuran,
                                    String penggunaan) {
        boolean aliasKelas = kodeJenis != null && kodeJenis.trim().equalsIgnoreCase("kelas");
        ImportJenis jenis = aliasKelas ? ImportJenis.MATA_KULIAH_BUKA : ImportJenis.fromKode(kodeJenis);
        String kodeHasil = aliasKelas ? "kelas" : jenis.getKode();
        // "kelas" = daftar kelas (dengan pemegang kelas); "mata-kuliah-buka" = daftar mata kuliah buka (dengan koordinator).
        Spesifikasi spek = aliasKelas ? spesifikasiKelas() : spesifikasi(jenis);

        String filterSemester = semester == null ? "" : semester.trim();
        if (!filterSemester.isEmpty() && spek.kolomSemester() == null) {
            filterSemester = "";
        }
        if (!filterSemester.isEmpty() && !filterSemester.matches("\\d{5}")) {
            throw AdminException.badRequest("Format semester tidak valid. Gunakan 5 digit, contoh 25261.");
        }

        String q = kataKunci == null ? "" : kataKunci.trim().toLowerCase(Locale.ROOT);
        if (q.length() > 100) {
            q = q.substring(0, 100);
        }
        int halamanAman = Math.max(halaman, 1);
        int ukuranAman = ukuran <= 0 ? UKURAN_DEFAULT : Math.min(ukuran, UKURAN_MAKS);

        StringBuilder dari = new StringBuilder(" FROM ").append(spek.from())
            .append(" WHERE (").append(spek.cari()).append(")");
        if (!filterSemester.isEmpty()) {
            dari.append(" AND TRIM(").append(spek.kolomSemester()).append(") = :semester");
        }
        String filterPenggunaan = penggunaan == null ? "" : penggunaan.trim().toLowerCase(Locale.ROOT);
        if (!filterPenggunaan.isEmpty()
            && !filterPenggunaan.equals(PENGGUNAAN_TERPAKAI) && !filterPenggunaan.equals(PENGGUNAAN_BELUM_TERPAKAI)) {
            throw AdminException.badRequest("Filter penggunaan tidak valid. Gunakan 'terpakai' atau 'belum-terpakai'.");
        }
        if (!aliasKelas && jenis == ImportJenis.MATA_KULIAH && !filterPenggunaan.isEmpty()) {
            dari.append(filterPenggunaan.equals(PENGGUNAAN_TERPAKAI) ? " AND EXISTS (" : " AND NOT EXISTS (")
                .append("SELECT 1 FROM MataKuliahBuka mkbPakai WHERE mkbPakai.matakuliah.idMatkul = mk.idMatkul)");
        }

        Query hitung = em.createQuery("SELECT COUNT(*)" + dari);
        Query isi = em.createQuery("SELECT " + spek.select() + dari + " ORDER BY " + spek.urut());
        for (Query query : List.of(hitung, isi)) {
            query.setParameter("q", "%" + q + "%");
            if (!filterSemester.isEmpty()) {
                query.setParameter("semester", filterSemester);
            }
        }
        isi.setFirstResult((halamanAman - 1) * ukuranAman);
        isi.setMaxResults(ukuranAman);

        long total = ((Number) hitung.getSingleResult()).longValue();
        List<Map<String, Object>> baris = new ArrayList<>();
        for (Object hasil : isi.getResultList()) {
            Object[] nilai = (Object[]) hasil;
            Map<String, Object> peta = new LinkedHashMap<>();
            for (int i = 0; i < spek.kolomData().size(); i++) {
                peta.put(spek.kolomData().get(i), format(nilai[i]));
            }
            baris.add(peta);
        }
        if (jenis == ImportJenis.JADWAL_UJIAN && !baris.isEmpty()) {
            perkayaPengawasUjian(baris);
        }

        int totalHalaman = (int) Math.max(1, (total + ukuranAman - 1) / ukuranAman);
        return new MasterDataPageDTO(kodeHasil, spek.kolomTampil(), baris, halamanAman, ukuranAman, total, totalHalaman);
    }

    private void perkayaPengawasUjian(List<Map<String, Object>> baris) {
        List<Integer> ujianIds = baris.stream()
            .map(r -> r.get("idUjian") instanceof Number n ? n.intValue() : null)
            .filter(Objects::nonNull)
            .toList();
        Map<Integer, List<DosenRingkasDTO>> perUjian = new HashMap<>();
        if (!ujianIds.isEmpty()) {
            for (PengawasUjian pu : pengawasUjianRepository.findByUjianIdsWithDosen(ujianIds)) {
                if (pu.getUjian() == null || pu.getDosen() == null) {
                    continue;
                }
                Integer idUjian = pu.getUjian().getIdUjian();
                String nidn = pu.getDosen().getNomorIndukDosen().trim();
                perUjian.computeIfAbsent(idUjian, k -> new ArrayList<>())
                    .add(new DosenRingkasDTO(nidn, pu.getDosen().getNama()));
            }
        }

        for (Map<String, Object> peta : baris) {
            Integer idUjian = peta.get("idUjian") instanceof Number n ? n.intValue() : null;
            List<DosenRingkasDTO> daftar = idUjian == null
                ? List.of()
                : perUjian.getOrDefault(idUjian, List.of());
            peta.put("pengawas1Nidn", daftar.size() > 0 ? daftar.get(0).nidn() : null);
            peta.put("pengawas1Nama", daftar.size() > 0 ? daftar.get(0).nama() : null);
            peta.put("pengawas2Nidn", daftar.size() > 1 ? daftar.get(1).nidn() : null);
            peta.put("pengawas2Nama", daftar.size() > 1 ? daftar.get(1).nama() : null);
            peta.put("pengawas3Nidn", daftar.size() > 2 ? daftar.get(2).nidn() : null);
            peta.put("pengawas3Nama", daftar.size() > 2 ? daftar.get(2).nama() : null);
            peta.put("daftarPengawas", daftar);
        }
    }

    private static String hitungStatusJadwal(long kelasAktif, long kuliahAktif, long ujianAktif) {
        if (kelasAktif == 0L && kuliahAktif == 0L && ujianAktif == 0L) {
            return STATUS_BELUM_DIINPUT;
        }
        if (kelasAktif > 0L && kuliahAktif > 0L && ujianAktif > 0L) {
            return STATUS_LENGKAP;
        }
        return STATUS_SEBAGIAN;
    }

    private Object format(Object nilai) {
        if (nilai == null) {
            return null;
        }
        if (nilai instanceof LocalTime t) {
            return t.format(FORMAT_JAM);
        }
        if (nilai instanceof LocalDate d) {
            return d.toString();
        }
        if (nilai instanceof String s) {
            return s.trim();
        }
        return nilai;
    }

    /** Satu baris per kelas: mata kuliah buka, koordinator, dan pemegang kelas (penanggung jawab, boleh kosong). */
    private Spesifikasi spesifikasiKelas() {
        return new Spesifikasi(
            List.of("semesterAkademik", "idMatkul", "namaMatkul", "sks", "nomorIndukKoordinator",
                "kodeKelas", "nomorIndukPenanggungJawab"),
            List.of("idKelas", "idMatkulBuka", "semesterAkademik", "idMatkul", "namaMatkul",
                "nomorIndukKoordinator", "namaKoordinator", "kodeKelas",
                "nomorIndukPenanggungJawab", "namaPenanggungJawab", "sks"),
            "k.idKelas, mkb.idMatkulBuka, mkb.semesterAkademik, mk.idMatkul, mk.nama, "
                + "kor.nomorIndukDosen, kor.nama, k.kodeKelas, pj.nomorIndukDosen, pj.nama, mk.sks",
            "Kelas k JOIN k.mataKuliahBuka mkb JOIN mkb.matakuliah mk JOIN mkb.koordinator kor "
                + "LEFT JOIN k.penanggungJawab pj",
            "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(kor.nomorIndukDosen) LIKE :q "
                + "OR LOWER(kor.nama) LIKE :q OR LOWER(k.kodeKelas) LIKE :q "
                + "OR LOWER(COALESCE(pj.nomorIndukDosen, '')) LIKE :q OR LOWER(COALESCE(pj.nama, '')) LIKE :q",
            "mkb.semesterAkademik",
            "mkb.semesterAkademik DESC, mk.idMatkul, k.kodeKelas"
        );
    }

    private Spesifikasi spesifikasi(ImportJenis jenis) {
        return switch (jenis) {
            case DOSEN -> new Spesifikasi(
                List.of("nomorIndukDosen", "nama", "email"),
                List.of("nomorIndukDosen", "nama", "email", "idAkun", "aktif"),
                "d.nomorIndukDosen, d.nama, a.email, a.idAkun, a.aktif",
                "Dosen d JOIN d.akun a",
                "LOWER(d.nomorIndukDosen) LIKE :q OR LOWER(d.nama) LIKE :q OR LOWER(a.email) LIKE :q",
                null,
                "d.nomorIndukDosen"
            );
            case MAHASISWA -> new Spesifikasi(
                List.of("npm", "nama", "email"),
                List.of("npm", "nama", "email", "idAkun", "aktif"),
                "m.npm, m.nama, a.email, a.idAkun, a.aktif",
                "Mahasiswa m JOIN m.akun a",
                "LOWER(m.npm) LIKE :q OR LOWER(m.nama) LIKE :q OR LOWER(a.email) LIKE :q",
                null,
                "m.npm"
            );
            case MATA_KULIAH -> new Spesifikasi(
                List.of("idMatkul", "nama", "sks"),
                List.of("idMatkul", "nama", "sks"),
                "mk.idMatkul, mk.nama, mk.sks",
                "MataKuliah mk",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q",
                null,
                "mk.idMatkul"
            );
            case MATA_KULIAH_BUKA -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "namaMatkul", "sks", "nomorIndukKoordinator", "namaKoordinator"),
                List.of("idMatkulBuka", "semesterAkademik", "idMatkul", "namaMatkul", "sks",
                    "nomorIndukKoordinator", "namaKoordinator"),
                "mkb.idMatkulBuka, mkb.semesterAkademik, mk.idMatkul, mk.nama, mk.sks, "
                    + "kor.nomorIndukDosen, kor.nama",
                "MataKuliahBuka mkb JOIN mkb.matakuliah mk JOIN mkb.koordinator kor",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(kor.nomorIndukDosen) LIKE :q "
                    + "OR LOWER(kor.nama) LIKE :q",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, mk.idMatkul"
            );
            case JADWAL_KULIAH -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "kodeKelas", "nomorIndukPengajar", "hari",
                    "jamMulai", "jamSelesai", "ruangan", "tipePertemuan"),
                List.of("idKuliah", "idKelas", "semesterAkademik", "idMatkul", "namaMatkul", "kodeKelas",
                    "nomorIndukPengajar", "namaPengajar", "hari", "jamMulai", "jamSelesai", "ruangan", "tipePertemuan"),
                "ku.idKuliah, k.idKelas, mkb.semesterAkademik, mk.idMatkul, mk.nama, k.kodeKelas, "
                    + "d.nomorIndukDosen, d.nama, ku.hari, ku.jamMulai, ku.jamSelesai, ku.ruangan, ku.tipePertemuan",
                "Kuliah ku JOIN ku.kelas k JOIN k.mataKuliahBuka mkb JOIN mkb.matakuliah mk "
                    + "JOIN ku.dosenPengajar d",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(d.nomorIndukDosen) LIKE :q "
                    + "OR LOWER(d.nama) LIKE :q OR LOWER(ku.ruangan) LIKE :q OR LOWER(k.kodeKelas) LIKE :q "
                    + "OR LOWER(ku.tipePertemuan) LIKE :q",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, mk.idMatkul, k.kodeKelas, ku.hari, ku.jamMulai"
            );
            case JADWAL_UJIAN -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "jenisUjian", "tanggal", "jamMulai", "jamSelesai",
                    "ruangan", "pengawas1", "pengawas2", "pengawas3"),
                List.of("idUjian", "idMatkulBuka", "semesterAkademik", "idMatkul", "namaMatkul",
                    "jenisUjian", "tanggal", "jamMulai", "jamSelesai", "ruangan"),
                "u.idUjian, mkb.idMatkulBuka, mkb.semesterAkademik, mk.idMatkul, mk.nama, "
                    + "u.jenisUjian, u.tanggal, u.jamMulai, u.jamSelesai, u.ruangan",
                "Ujian u JOIN u.mataKuliahBuka mkb JOIN mkb.matakuliah mk",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(u.ruangan) LIKE :q "
                    + "OR LOWER(u.jenisUjian) LIKE :q "
                    + "OR EXISTS (SELECT 1 FROM PengawasUjian pu JOIN pu.dosen pd "
                    + "WHERE pu.ujian = u AND (LOWER(pd.nama) LIKE :q OR LOWER(pd.nomorIndukDosen) LIKE :q))",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, u.tanggal, u.jamMulai, mk.idMatkul"
            );
        };
    }
}
