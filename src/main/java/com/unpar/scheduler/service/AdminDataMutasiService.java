package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.AksiHasilDTO;
import com.unpar.scheduler.dto.admin.DampakDTO;
import com.unpar.scheduler.dto.admin.DampakItemDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.exception.PenerjemahKonflikData;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.UjianRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ubah (Edit) dan Hapus data master perkuliahan langsung dari tabel Data Tersimpan.
 * <p>
 * Validasi isian memakai aturan yang sama dengan import Excel. Penghapusan selalu didahului
 * ringkasan dampak: data yang masih dipakai data lain diblokir, sedangkan data turunan yang
 * ikut terhapus ditampilkan jumlahnya agar admin tahu apa yang akan hilang.
 */
@Service
public class AdminDataMutasiService {

    private static final Logger log = LoggerFactory.getLogger(AdminDataMutasiService.class);
    private static final int SKS_MAKS = 24;

    private final EntityManager em;
    private final AkunRepository akunRepository;
    private final DosenRepository dosenRepository;
    private final MahasiswaRepository mahasiswaRepository;
    private final MataKuliahRepository mataKuliahRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final UjianRepository ujianRepository;

    public AdminDataMutasiService(EntityManager em,
                                  AkunRepository akunRepository,
                                  DosenRepository dosenRepository,
                                  MahasiswaRepository mahasiswaRepository,
                                  MataKuliahRepository mataKuliahRepository,
                                  KelasRepository kelasRepository,
                                  KuliahRepository kuliahRepository,
                                  UjianRepository ujianRepository) {
        this.em = em;
        this.akunRepository = akunRepository;
        this.dosenRepository = dosenRepository;
        this.mahasiswaRepository = mahasiswaRepository;
        this.mataKuliahRepository = mataKuliahRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.ujianRepository = ujianRepository;
    }

    // ===================================================================== UBAH

    @Transactional
    public AksiHasilDTO ubah(String kodeJenis, String id, Map<String, Object> isian) {
        ImportJenis jenis = ImportJenis.fromKode(kodeJenis);
        ImportRow r = new ImportRow(0, bersihkan(isian));
        ImportErrors errors = new ImportErrors();

        try {
            switch (jenis) {
                case DOSEN -> ubahDosen(id, r, errors);
                case MAHASISWA -> ubahMahasiswa(id, r, errors);
                case MATA_KULIAH -> ubahMataKuliah(id, r, errors);
                case MATA_KULIAH_BUKA -> ubahKelas(idAngka(id), r, errors);
                case JADWAL_KULIAH -> ubahKuliah(idAngka(id), r, errors);
                case JADWAL_UJIAN -> ubahUjian(idAngka(id), r, errors);
            }
            em.flush();
        } catch (PersistenceException | DataAccessException e) {
            log.warn("Ubah {} {} gagal: {}", jenis.getKode(), id, e.getMessage());
            throw PenerjemahKonflikData.terjemahkan(e);
        }
        log.info("Admin mengubah data {} id={}", jenis.getKode(), id);
        return new AksiHasilDTO("Data berhasil diperbarui.");
    }

    private void ubahDosen(String id, ImportRow r, ImportErrors errors) {
        Dosen d = dosenRepository.findAllWithAkunByNomorIndukDosenIn(List.of(id)).stream().findFirst()
            .orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String nama = r.teksWajib("nama", 100, errors);
        String email = r.email("email", errors);
        cekEmailUnik(email, d.getAkun(), errors);
        errors.throwIfAnyEdit();
        d.setNama(nama);
        d.getAkun().setEmail(email);
    }

    private void ubahMahasiswa(String id, ImportRow r, ImportErrors errors) {
        Mahasiswa m = mahasiswaRepository.findAllWithAkunByNpmIn(List.of(id)).stream().findFirst()
            .orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String nama = r.teksWajib("nama", 100, errors);
        String email = r.email("email", errors);
        cekEmailUnik(email, m.getAkun(), errors);
        errors.throwIfAnyEdit();
        m.setNama(nama);
        m.getAkun().setEmail(email);
    }

    private void cekEmailUnik(String email, Akun pemilikSaatIni, ImportErrors errors) {
        if (email == null) {
            return;
        }
        boolean dipakaiLain = akunRepository.findAllByEmailLowerIn(List.of(email)).stream()
            .anyMatch(a -> !a.getIdAkun().equals(pemilikSaatIni.getIdAkun()));
        if (dipakaiLain) {
            errors.add(0, "email", "Email '" + email + "' sudah terdaftar pada akun lain. Email harus unik.");
        }
    }

    private void ubahMataKuliah(String id, ImportRow r, ImportErrors errors) {
        MataKuliah mk = mataKuliahRepository.findById(id).orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String nama = r.teksWajib("nama", 100, errors);
        Integer sks = r.angka("sks", 1, SKS_MAKS, errors);
        errors.throwIfAnyEdit();
        mk.setNama(nama);
        mk.setSks(sks.shortValue());
    }

    private void ubahKelas(int idKelas, ImportRow r, ImportErrors errors) {
        Kelas kelas = kelasRepository.findById(idKelas).orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String kode = r.kodeKelas("kodeKelas", errors);
        String koordinator = r.identitas("nomorIndukKoordinator", errors);
        String pj = r.identitasOpsional("nomorIndukPenanggungJawab", errors);

        Map<String, Dosen> dosen = cariDosen(koordinator, pj);
        if (koordinator != null && !dosen.containsKey(koordinator)) {
            errors.add(0, "nomorIndukKoordinator", "Dosen koordinator '" + koordinator + "' belum terdaftar.");
        }
        if (pj != null && !dosen.containsKey(pj)) {
            errors.add(0, "nomorIndukPenanggungJawab", "Dosen penanggung jawab '" + pj + "' belum terdaftar.");
        }
        if (kode != null) {
            Number sama = (Number) em.createQuery("SELECT COUNT(k) FROM Kelas k WHERE k.mataKuliahBuka = :mkb "
                    + "AND UPPER(k.kodeKelas) = :kode AND k.idKelas <> :id")
                .setParameter("mkb", kelas.getMataKuliahBuka())
                .setParameter("kode", kode)
                .setParameter("id", idKelas)
                .getSingleResult();
            if (sama.longValue() > 0) {
                errors.add(0, "kodeKelas", "Kode kelas '" + kode + "' sudah dipakai pada mata kuliah dan semester ini.");
            }
        }
        errors.throwIfAnyEdit();

        kelas.setKodeKelas(kode);
        kelas.setPenanggungJawab(pj == null ? null : dosen.get(pj));
        // Satu mata kuliah buka hanya punya satu koordinator: berlaku untuk semua kelasnya.
        kelas.getMataKuliahBuka().setKoordinator(dosen.get(koordinator));
    }

    private void ubahKuliah(int idKuliah, ImportRow r, ImportErrors errors) {
        Kuliah kuliah = kuliahRepository.findById(idKuliah).orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String pengajar = r.identitas("nomorIndukPengajar", errors);
        Short hari = r.hari("hari", errors);
        LocalTime mulai = r.jam("jamMulai", errors);
        LocalTime selesai = r.jam("jamSelesai", errors);
        String ruangan = r.teksWajib("ruangan", 20, errors);
        String tipe = r.teksWajib("tipePertemuan", 20, errors);

        if (mulai != null && selesai != null && !selesai.isAfter(mulai)) {
            errors.add(0, "jamSelesai", "Jam selesai (" + selesai + ") harus setelah jam mulai (" + mulai + ").");
        }
        Map<String, Dosen> dosen = cariDosen(pengajar);
        if (pengajar != null && !dosen.containsKey(pengajar)) {
            errors.add(0, "nomorIndukPengajar", "Dosen pengajar '" + pengajar + "' belum terdaftar.");
        }
        if (hari != null && mulai != null) {
            Number sama = (Number) em.createQuery("SELECT COUNT(ku) FROM Kuliah ku WHERE ku.kelas = :kelas "
                    + "AND ku.hari = :hari AND ku.jamMulai = :mulai AND ku.idKuliah <> :id")
                .setParameter("kelas", kuliah.getKelas())
                .setParameter("hari", hari)
                .setParameter("mulai", mulai)
                .setParameter("id", idKuliah)
                .getSingleResult();
            if (sama.longValue() > 0) {
                errors.add(0, "jamMulai", "Kelas ini sudah punya sesi pada hari dan jam mulai yang sama.");
            }
        }
        errors.throwIfAnyEdit();

        kuliah.setDosenPengajar(dosen.get(pengajar));
        kuliah.setHari(hari);
        kuliah.setJamMulai(mulai);
        kuliah.setJamSelesai(selesai);
        kuliah.setRuangan(ruangan);
        kuliah.setTipePertemuan(tipe);
    }

    private void ubahUjian(int idUjian, ImportRow r, ImportErrors errors) {
        Ujian ujian = ujianRepository.findById(idUjian).orElseThrow(AdminDataMutasiService::tidakDitemukan);
        String jenis = r.pilihan("jenisUjian", List.of("UTS", "UAS"), errors);
        LocalDate tanggal = r.tanggal("tanggal", errors);
        LocalTime mulai = r.jam("jamMulai", errors);
        LocalTime selesai = r.jam("jamSelesai", errors);
        String ruangan = r.teksWajib("ruangan", 20, errors);

        if (mulai != null && selesai != null && !selesai.isAfter(mulai)) {
            errors.add(0, "jamSelesai", "Jam selesai (" + selesai + ") harus setelah jam mulai (" + mulai + ").");
        }
        if (jenis != null && ruangan != null) {
            Number sama = (Number) em.createQuery("SELECT COUNT(u) FROM Ujian u WHERE u.mataKuliahBuka = :mkb "
                    + "AND u.jenisUjian = :jenis AND u.ruangan = :ruangan AND u.idUjian <> :id")
                .setParameter("mkb", ujian.getMataKuliahBuka())
                .setParameter("jenis", jenis)
                .setParameter("ruangan", ruangan)
                .setParameter("id", idUjian)
                .getSingleResult();
            if (sama.longValue() > 0) {
                errors.add(0, "ruangan", jenis + " mata kuliah ini di ruangan " + ruangan + " sudah terdaftar.");
            }
        }
        errors.throwIfAnyEdit();

        ujian.setJenisUjian(jenis);
        ujian.setTanggal(tanggal);
        ujian.setJamMulai(mulai);
        ujian.setJamSelesai(selesai);
        ujian.setRuangan(ruangan);
    }

    // ================================================================== DAMPAK

    @Transactional(readOnly = true)
    public DampakDTO dampak(String kodeJenis, String id) {
        ImportJenis jenis = ImportJenis.fromKode(kodeJenis);
        return switch (jenis) {
            case DOSEN -> dampakDosen(id);
            case MAHASISWA -> dampakMahasiswa(id);
            case MATA_KULIAH -> dampakMataKuliah(id);
            case MATA_KULIAH_BUKA -> dampakKelas(idAngka(id));
            case JADWAL_KULIAH -> dampakKuliah(idAngka(id));
            case JADWAL_UJIAN -> dampakUjian(idAngka(id));
        };
    }

    private DampakDTO dampakDosen(String nid) {
        wajibAda(dosenRepository.findAllWithAkunByNomorIndukDosenIn(List.of(nid)).isEmpty());
        List<DampakItemDTO> dipakai = new ArrayList<>();
        tambahJikaAda(dipakai, "koordinator mata kuliah buka",
            hitung("SELECT COUNT(*) FROM mata_kuliah_buka WHERE nomor_induk_koordinator = ?1", nid));
        tambahJikaAda(dipakai, "penanggung jawab kelas",
            hitung("SELECT COUNT(*) FROM kelas WHERE nomor_induk_penanggung_jawab = ?1", nid));
        tambahJikaAda(dipakai, "pengajar pada jadwal kuliah",
            hitung("SELECT COUNT(*) FROM kuliah WHERE nomor_induk_pengajar = ?1", nid));
        tambahJikaAda(dipakai, "pengawas jadwal ujian",
            hitung("SELECT COUNT(*) FROM pengawas_ujian WHERE nomor_induk_pengawas = ?1", nid));
        if (!dipakai.isEmpty()) {
            return new DampakDTO(false,
                "Dosen ini masih dipakai pada data lain, sehingga tidak dapat dihapus. Ganti atau hapus "
                    + "keterkaitannya terlebih dahulu.",
                dipakai, null);
        }
        return new DampakDTO(true, null, List.of(new DampakItemDTO("akun login dosen", 1)), null);
    }

    private DampakDTO dampakMahasiswa(String npm) {
        wajibAda(mahasiswaRepository.findAllWithAkunByNpmIn(List.of(npm)).isEmpty());
        List<DampakItemDTO> ikut = new ArrayList<>();
        tambahJikaAda(ikut, "keikutsertaan di kelas",
            hitung("SELECT COUNT(*) FROM peserta_kelas WHERE npm = ?1", npm));
        tambahJikaAda(ikut, "keanggotaan kelompok presentasi",
            hitung("SELECT COUNT(*) FROM anggota_kelompok WHERE npm = ?1", npm));
        ikut.add(new DampakItemDTO("akun login mahasiswa", 1));
        return new DampakDTO(true, null, ikut, null);
    }

    private DampakDTO dampakMataKuliah(String id) {
        wajibAda(mataKuliahRepository.findById(id).isEmpty());
        long dibuka = hitung("SELECT COUNT(*) FROM mata_kuliah_buka WHERE id_matkul = ?1", id);
        if (dibuka > 0) {
            return new DampakDTO(false,
                "Mata kuliah ini sudah dibuka pada " + dibuka + " semester. Hapus dahulu data Mata Kuliah Buka "
                    + "& Kelas yang memakainya, baru mata kuliahnya dapat dihapus.",
                List.of(new DampakItemDTO("pembukaan mata kuliah (semester)", dibuka)), null);
        }
        return new DampakDTO(true, null, List.of(), null);
    }

    private DampakDTO dampakKelas(int idKelas) {
        Kelas kelas = kelasRepository.findById(idKelas).orElseThrow(AdminDataMutasiService::tidakDitemukan);
        List<DampakItemDTO> ikut = new ArrayList<>();
        tambahJikaAda(ikut, "jadwal kuliah kelas ini",
            hitung("SELECT COUNT(*) FROM kuliah WHERE id_kelas = ?1", idKelas));
        tambahJikaAda(ikut, "peserta kelas (mahasiswa terdaftar)",
            hitung("SELECT COUNT(*) FROM peserta_kelas WHERE id_kelas = ?1", idKelas));
        tambahJikaAda(ikut, "kelompok presentasi",
            hitung("SELECT COUNT(*) FROM kelompok WHERE id_kelas = ?1", idKelas));
        tambahJikaAda(ikut, "anggota kelompok",
            hitung("SELECT COUNT(*) FROM anggota_kelompok WHERE id_kelas = ?1", idKelas));
        tambahJikaAda(ikut, "jadwal presentasi",
            hitung("SELECT COUNT(*) FROM presentasi p JOIN kelompok k ON k.id_kelompok = p.id_kelompok "
                + "WHERE k.id_kelas = ?1", idKelas));

        String catatan = null;
        long jumlahKelas = hitung("SELECT COUNT(*) FROM kelas WHERE id_matkul_buka = ?1",
            kelas.getMataKuliahBuka().getIdMatkulBuka());
        if (jumlahKelas <= 1) {
            catatan = "Ini kelas terakhir pada mata kuliah buka tersebut. Jadwal ujian mata kuliah ini tidak "
                + "ikut terhapus; hapus lewat tab Jadwal Ujian bila perlu.";
        }
        return new DampakDTO(true, null, ikut, catatan);
    }

    private DampakDTO dampakKuliah(int idKuliah) {
        wajibAda(kuliahRepository.findById(idKuliah).isEmpty());
        return new DampakDTO(true, null, List.of(), null);
    }

    private DampakDTO dampakUjian(int idUjian) {
        wajibAda(ujianRepository.findById(idUjian).isEmpty());
        List<DampakItemDTO> ikut = new ArrayList<>();
        tambahJikaAda(ikut, "penugasan pengawas ujian",
            hitung("SELECT COUNT(*) FROM pengawas_ujian WHERE id_ujian = ?1", idUjian));
        return new DampakDTO(true, null, ikut, null);
    }

    // ================================================================== HAPUS

    @Transactional
    public AksiHasilDTO hapus(String kodeJenis, String id) {
        ImportJenis jenis = ImportJenis.fromKode(kodeJenis);

        // Periksa ulang di dalam transaksi yang sama: data yang masih dipakai tidak boleh terhapus.
        DampakDTO dampak = dampak(kodeJenis, id);
        if (!dampak.bisaDihapus()) {
            throw AdminException.conflict(dampak.alasanBlokir());
        }

        try {
            switch (jenis) {
                case DOSEN -> hapusDosen(id);
                case MAHASISWA -> hapusMahasiswa(id);
                case MATA_KULIAH -> eksekusi("DELETE FROM mata_kuliah WHERE id_matkul = ?1", id);
                case MATA_KULIAH_BUKA -> hapusKelas(idAngka(id));
                case JADWAL_KULIAH -> eksekusi("DELETE FROM kuliah WHERE id_kuliah = ?1", idAngka(id));
                case JADWAL_UJIAN -> {
                    int idUjian = idAngka(id);
                    eksekusi("DELETE FROM pengawas_ujian WHERE id_ujian = ?1", idUjian);
                    eksekusi("DELETE FROM ujian WHERE id_ujian = ?1", idUjian);
                }
            }
            em.flush();
        } catch (PersistenceException | DataAccessException e) {
            log.warn("Hapus {} {} gagal: {}", jenis.getKode(), id, e.getMessage());
            throw PenerjemahKonflikData.terjemahkan(e);
        }
        log.info("Admin menghapus data {} id={}", jenis.getKode(), id);
        return new AksiHasilDTO("Data berhasil dihapus.");
    }

    private void hapusDosen(String nid) {
        Integer idAkun = idAkun("SELECT id_akun FROM dosen WHERE nomor_induk_dosen = ?1", nid);
        eksekusi("DELETE FROM dosen WHERE nomor_induk_dosen = ?1", nid);
        eksekusi("DELETE FROM akun WHERE id_akun = ?1", idAkun);
    }

    private void hapusMahasiswa(String npm) {
        Integer idAkun = idAkun("SELECT id_akun FROM mahasiswa WHERE npm = ?1", npm);
        eksekusi("DELETE FROM anggota_kelompok WHERE npm = ?1", npm);
        eksekusi("DELETE FROM peserta_kelas WHERE npm = ?1", npm);
        eksekusi("DELETE FROM mahasiswa WHERE npm = ?1", npm);
        eksekusi("DELETE FROM akun WHERE id_akun = ?1", idAkun);
    }

    private void hapusKelas(int idKelas) {
        eksekusi("DELETE FROM presentasi WHERE id_kelompok IN (SELECT id_kelompok FROM kelompok WHERE id_kelas = ?1)",
            idKelas);
        eksekusi("DELETE FROM anggota_kelompok WHERE id_kelas = ?1", idKelas);
        eksekusi("DELETE FROM kelompok WHERE id_kelas = ?1", idKelas);
        eksekusi("DELETE FROM peserta_kelas WHERE id_kelas = ?1", idKelas);
        eksekusi("DELETE FROM kuliah WHERE id_kelas = ?1", idKelas);
        eksekusi("DELETE FROM kelas WHERE id_kelas = ?1", idKelas);
    }

    // ================================================================ utilitas

    private static AdminException tidakDitemukan() {
        return AdminException.notFound("Data tidak ditemukan atau sudah dihapus.");
    }

    private static void wajibAda(boolean kosong) {
        if (kosong) {
            throw tidakDitemukan();
        }
    }

    private static int idAngka(String id) {
        try {
            return Integer.parseInt(id);
        } catch (NumberFormatException e) {
            throw AdminException.badRequest("ID data tidak valid.");
        }
    }

    private static void tambahJikaAda(List<DampakItemDTO> daftar, String label, long jumlah) {
        if (jumlah > 0) {
            daftar.add(new DampakItemDTO(label, jumlah));
        }
    }

    private long hitung(String sql, Object parameter) {
        return ((Number) em.createNativeQuery(sql).setParameter(1, parameter).getSingleResult()).longValue();
    }

    private Integer idAkun(String sql, Object parameter) {
        return ((Number) em.createNativeQuery(sql).setParameter(1, parameter).getSingleResult()).intValue();
    }

    private void eksekusi(String sql, Object parameter) {
        em.createNativeQuery(sql).setParameter(1, parameter).executeUpdate();
    }

    private Map<String, Dosen> cariDosen(String... nid) {
        Set<String> id = new HashSet<>();
        for (String n : nid) {
            if (n != null) {
                id.add(n);
            }
        }
        if (id.isEmpty()) {
            return Map.of();
        }
        return dosenRepository.findAllById(id).stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), d -> d));
    }

    /** Teks dipangkas; isian kosong dianggap tidak diisi; nilai non-teks dipertahankan. */
    private static Map<String, Object> bersihkan(Map<String, Object> isian) {
        Map<String, Object> hasil = new HashMap<>();
        if (isian == null) {
            return hasil;
        }
        for (Map.Entry<String, Object> e : isian.entrySet()) {
            Object nilai = e.getValue();
            if (nilai instanceof String s) {
                String t = s.trim();
                nilai = t.isEmpty() ? null : t;
            } else if (nilai instanceof Collection<?> || nilai instanceof Map<?, ?>) {
                nilai = null;
            }
            hasil.put(e.getKey(), nilai);
        }
        return hasil;
    }
}
