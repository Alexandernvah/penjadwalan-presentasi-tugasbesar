package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.AdminSummaryDTO;
import com.unpar.scheduler.dto.admin.MasterDataPageDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tampilan data master perkuliahan yang sudah tersimpan (langkah "memperbarui daftar tampilan
 * data master" pada UC-04) beserta ringkasan angka untuk dashboard admin.
 */
@Service
@Transactional(readOnly = true)
public class AdminMasterDataService {

    private static final int UKURAN_DEFAULT = 10;
    private static final int UKURAN_MAKS = 100;
    private static final DateTimeFormatter FORMAT_JAM = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    /**
     * Definisi query daftar satu jenis data. Ekspresi {@code select} harus berurutan sama
     * dengan {@code kolom}.
     */
    private record Spesifikasi(List<String> kolom, String select, String idExpr, String from,
                               String cari, String kolomSemester, String urut) {
    }

    private final EntityManager em;
    private final DosenRepository dosenRepository;
    private final MahasiswaRepository mahasiswaRepository;
    private final MataKuliahRepository mataKuliahRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;

    public AdminMasterDataService(EntityManager em,
                                  DosenRepository dosenRepository,
                                  MahasiswaRepository mahasiswaRepository,
                                  MataKuliahRepository mataKuliahRepository,
                                  MataKuliahBukaRepository mataKuliahBukaRepository,
                                  KelasRepository kelasRepository,
                                  KuliahRepository kuliahRepository,
                                  UjianRepository ujianRepository) {
        this.em = em;
        this.dosenRepository = dosenRepository;
        this.mahasiswaRepository = mahasiswaRepository;
        this.mataKuliahRepository = mataKuliahRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
    }

    public AdminSummaryDTO ringkasan() {
        List<String> semester = mataKuliahBukaRepository.findDistinctSemester().stream().map(String::trim).toList();
        return new AdminSummaryDTO(
            dosenRepository.count(),
            mahasiswaRepository.count(),
            mataKuliahRepository.count(),
            kelasRepository.count(),
            kuliahRepository.count(),
            ujianRepository.count(),
            semester
        );
    }

    public MasterDataPageDTO daftar(String kodeJenis, String semester, String kataKunci, int halaman, int ukuran) {
        ImportJenis jenis = ImportJenis.fromKode(kodeJenis);
        Spesifikasi spek = spesifikasi(jenis);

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
            dari.append(" AND ").append(spek.kolomSemester()).append(" = :semester");
        }

        Query hitung = em.createQuery("SELECT COUNT(*)" + dari);
        Query isi = em.createQuery("SELECT " + spek.select() + ", " + spek.idExpr() + dari
            + " ORDER BY " + spek.urut());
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
            for (int i = 0; i < spek.kolom().size(); i++) {
                peta.put(spek.kolom().get(i), format(nilai[i]));
            }
            // Pengenal baris untuk aksi Edit/Hapus (kunci alami, atau id baris untuk kelas/kuliah/ujian).
            peta.put("id", format(nilai[spek.kolom().size()]));
            baris.add(peta);
        }

        int totalHalaman = (int) Math.max(1, (total + ukuranAman - 1) / ukuranAman);
        return new MasterDataPageDTO(jenis.getKode(), spek.kolom(), baris, halamanAman, ukuranAman, total, totalHalaman);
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

    private Spesifikasi spesifikasi(ImportJenis jenis) {
        return switch (jenis) {
            case DOSEN -> new Spesifikasi(
                List.of("nomorIndukDosen", "nama", "email"),
                "d.nomorIndukDosen, d.nama, a.email",
                "d.nomorIndukDosen",
                "Dosen d JOIN d.akun a",
                "LOWER(d.nomorIndukDosen) LIKE :q OR LOWER(d.nama) LIKE :q OR LOWER(a.email) LIKE :q",
                null,
                "d.nomorIndukDosen"
            );
            case MAHASISWA -> new Spesifikasi(
                List.of("npm", "nama", "email"),
                "m.npm, m.nama, a.email",
                "m.npm",
                "Mahasiswa m JOIN m.akun a",
                "LOWER(m.npm) LIKE :q OR LOWER(m.nama) LIKE :q OR LOWER(a.email) LIKE :q",
                null,
                "m.npm"
            );
            case MATA_KULIAH -> new Spesifikasi(
                List.of("idMatkul", "nama", "sks"),
                "mk.idMatkul, mk.nama, mk.sks",
                "mk.idMatkul",
                "MataKuliah mk",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q",
                null,
                "mk.idMatkul"
            );
            case MATA_KULIAH_BUKA -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "namaMatkul", "nomorIndukKoordinator",
                    "kodeKelas", "nomorIndukPenanggungJawab"),
                "mkb.semesterAkademik, mk.idMatkul, mk.nama, kor.nomorIndukDosen, k.kodeKelas, pj.nomorIndukDosen",
                "k.idKelas",
                "Kelas k JOIN k.mataKuliahBuka mkb JOIN mkb.matakuliah mk JOIN mkb.koordinator kor "
                    + "LEFT JOIN k.penanggungJawab pj",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(kor.nomorIndukDosen) LIKE :q "
                    + "OR LOWER(k.kodeKelas) LIKE :q",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, mk.idMatkul, k.kodeKelas"
            );
            case JADWAL_KULIAH -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "kodeKelas", "nomorIndukPengajar", "hari",
                    "jamMulai", "jamSelesai", "ruangan", "tipePertemuan"),
                "mkb.semesterAkademik, mk.idMatkul, k.kodeKelas, d.nomorIndukDosen, ku.hari, "
                    + "ku.jamMulai, ku.jamSelesai, ku.ruangan, ku.tipePertemuan",
                "ku.idKuliah",
                "Kuliah ku JOIN ku.kelas k JOIN k.mataKuliahBuka mkb JOIN mkb.matakuliah mk "
                    + "JOIN ku.dosenPengajar d",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(d.nomorIndukDosen) LIKE :q "
                    + "OR LOWER(ku.ruangan) LIKE :q OR LOWER(k.kodeKelas) LIKE :q",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, mk.idMatkul, k.kodeKelas, ku.hari, ku.jamMulai"
            );
            case JADWAL_UJIAN -> new Spesifikasi(
                List.of("semesterAkademik", "idMatkul", "jenisUjian", "tanggal", "jamMulai", "jamSelesai", "ruangan"),
                "mkb.semesterAkademik, mk.idMatkul, u.jenisUjian, u.tanggal, u.jamMulai, u.jamSelesai, u.ruangan",
                "u.idUjian",
                "Ujian u JOIN u.mataKuliahBuka mkb JOIN mkb.matakuliah mk",
                "LOWER(mk.idMatkul) LIKE :q OR LOWER(mk.nama) LIKE :q OR LOWER(u.ruangan) LIKE :q "
                    + "OR LOWER(u.jenisUjian) LIKE :q",
                "mkb.semesterAkademik",
                "mkb.semesterAkademik DESC, u.tanggal, u.jamMulai, mk.idMatkul"
            );
        };
    }
}
