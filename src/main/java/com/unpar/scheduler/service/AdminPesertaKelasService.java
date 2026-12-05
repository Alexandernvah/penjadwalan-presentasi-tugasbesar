package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.KelasPesertaAdminDTO;
import com.unpar.scheduler.dto.admin.MahasiswaPilihanAdminDTO;
import com.unpar.scheduler.dto.admin.PesertaMahasiswaPageDTO;
import com.unpar.scheduler.dto.admin.PesertaRingkasDTO;
import com.unpar.scheduler.dto.admin.PilihanKelasAdminDTO;
import com.unpar.scheduler.dto.admin.ResetPilihanResultDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Peserta kelas pada portal Admin: melihat siapa saja yang sudah memilih tiap kelas, melihat pilihan kelas tiap
 * mahasiswa, dan mereset pilihan seorang mahasiswa. Setelah mahasiswa menyimpan pilihannya, pilihan itu terkunci
 * baginya ({@code MahasiswaMatkulService#simpanMatkul}); reset oleh admin membuka kunci tersebut.
 */
@Service
public class AdminPesertaKelasService {

    static final String STATUS_SEMUA = "semua";
    static final String STATUS_SUDAH = "sudah";
    static final String STATUS_BELUM = "belum";

    private static final int UKURAN_DEFAULT = 10;
    private static final int UKURAN_MAKS = 100;
    private static final int KATA_KUNCI_MAKS = 100;

    private final KelasRepository kelasRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final MahasiswaRepository mahasiswaRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final PresentasiRepository presentasiRepository;

    public AdminPesertaKelasService(
        KelasRepository kelasRepository,
        PesertaKelasRepository pesertaKelasRepository,
        MahasiswaRepository mahasiswaRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        PresentasiRepository presentasiRepository
    ) {
        this.kelasRepository = kelasRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.mahasiswaRepository = mahasiswaRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.presentasiRepository = presentasiRepository;
    }

    /** Semua kelas pada semester tersebut (termasuk yang belum punya peserta), lengkap dengan daftar pesertanya. */
    @Transactional(readOnly = true)
    public List<KelasPesertaAdminDTO> daftarPerKelas(String semester) {
        String kodeSemester = AdminInputValidator.semesterWajib(semester);

        Map<Integer, List<PesertaRingkasDTO>> pesertaPerKelas = new HashMap<>();
        for (PesertaKelas pk : pesertaKelasRepository.findBySemesterWithDetails(kodeSemester)) {
            pesertaPerKelas
                .computeIfAbsent(pk.getKelas().getIdKelas(), id -> new ArrayList<>())
                .add(new PesertaRingkasDTO(bersih(pk.getMahasiswa().getNpm()), pk.getMahasiswa().getNama()));
        }

        return kelasRepository.findBySemester(kodeSemester).stream()
            .sorted(Comparator
                .comparing((Kelas k) -> bersih(k.getMataKuliahBuka().getMatakuliah().getIdMatkul()))
                .thenComparing(k -> bersih(k.getKodeKelas())))
            .map(kelas -> {
                List<PesertaRingkasDTO> peserta = pesertaPerKelas.getOrDefault(kelas.getIdKelas(), List.of());
                MataKuliah matkul = kelas.getMataKuliahBuka().getMatakuliah();
                return new KelasPesertaAdminDTO(
                    kelas.getIdKelas(),
                    bersih(matkul.getIdMatkul()),
                    matkul.getNama(),
                    bersih(kelas.getKodeKelas()),
                    kelas.getPenanggungJawab() == null ? null : kelas.getPenanggungJawab().getNama(),
                    peserta.size(),
                    peserta
                );
            })
            .toList();
    }

    /**
     * Daftar mahasiswa beserta kelas yang mereka pilih pada semester tersebut.
     *
     * @param status {@code semua} (default), {@code sudah} (sudah menyimpan pilihan), atau {@code belum}
     */
    @Transactional(readOnly = true)
    public PesertaMahasiswaPageDTO daftarPerMahasiswa(
        String semester, String kataKunci, String status, int halaman, int ukuran
    ) {
        String kodeSemester = AdminInputValidator.semesterWajib(semester);
        String filterStatus = normalisasiStatus(status);
        String pola = polaCari(kataKunci);
        int halamanAman = Math.max(halaman, 1);
        int ukuranAman = ukuran <= 0 ? UKURAN_DEFAULT : Math.min(ukuran, UKURAN_MAKS);
        PageRequest paging = PageRequest.of(halamanAman - 1, ukuranAman);

        Page<Mahasiswa> hasil = switch (filterStatus) {
            case STATUS_SUDAH -> mahasiswaRepository.cariSudahMengisiKelas(pola, kodeSemester, paging);
            case STATUS_BELUM -> mahasiswaRepository.cariBelumMengisiKelas(pola, kodeSemester, paging);
            default -> mahasiswaRepository.cariUntukPeserta(pola, paging);
        };

        List<MahasiswaPilihanAdminDTO> baris = susunBaris(hasil.getContent(), kodeSemester);
        int totalHalaman = Math.max(1, hasil.getTotalPages());
        return new PesertaMahasiswaPageDTO(
            baris,
            halamanAman,
            ukuranAman,
            hasil.getTotalElements(),
            totalHalaman,
            mahasiswaRepository.count(),
            pesertaKelasRepository.countMahasiswaBySemester(kodeSemester)
        );
    }

    /**
     * Menghapus seluruh pilihan kelas seorang mahasiswa pada satu semester sehingga ia dapat mengisi ulang.
     * Keanggotaannya di kelompok tugas besar pada kelas-kelas itu ikut dihapus, tetapi hanya bila
     * {@code keluarkanDariKelompok} true, dan ditolak bila kelompoknya sudah punya jadwal presentasi.
     */
    @Transactional
    public ResetPilihanResultDTO reset(String npmPath, String semester, boolean keluarkanDariKelompok) {
        String npm = AdminInputValidator.identitasWajib(npmPath, "NPM");
        String kodeSemester = AdminInputValidator.semesterWajib(semester);
        String labelSemester = SemesterAkademikResolver.formatSemesterLabel(kodeSemester);

        // Dikunci seperti saat mahasiswa menyimpan pilihan, sehingga reset dan submit tidak saling menimpa.
        Mahasiswa mahasiswa = mahasiswaRepository.findByNpmForUpdate(npm)
            .orElseThrow(() -> AdminException.notFound("Mahasiswa dengan NPM '" + npm + "' tidak ditemukan."));

        List<PesertaKelas> pilihan = pesertaKelasRepository.findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), kodeSemester);
        if (pilihan.isEmpty()) {
            throw AdminException.conflict(
                "Mahasiswa '" + mahasiswa.getNama() + "' belum memiliki pilihan mata kuliah pada Semester "
                    + labelSemester + ", jadi tidak ada yang perlu direset."
            );
        }

        List<AnggotaKelompok> keanggotaan = anggotaKelompokRepository
            .findByMahasiswaNpmInAndSemesterWithDetails(List.of(mahasiswa.getNpm()), kodeSemester);
        if (!keanggotaan.isEmpty()) {
            Set<Integer> terjadwal = kelompokTerjadwal(keanggotaan);
            List<String> terkunci = keanggotaan.stream()
                .filter(a -> terjadwal.contains(a.getKelompok().getIdKelompok()))
                .map(AdminPesertaKelasService::labelKeanggotaan)
                .toList();
            if (!terkunci.isEmpty()) {
                throw AdminException.conflict(
                    "Pilihan tidak dapat direset karena kelompok tugas besar mahasiswa ini sudah memiliki jadwal presentasi: "
                        + String.join("; ", terkunci)
                        + ". Hapus jadwal presentasi tersebut lebih dulu."
                );
            }
            if (!keluarkanDariKelompok) {
                throw AdminException.conflict(
                    "Mahasiswa '" + mahasiswa.getNama() + "' masih tergabung di " + keanggotaan.size()
                        + " kelompok tugas besar ("
                        + String.join("; ", keanggotaan.stream().map(AdminPesertaKelasService::labelKeanggotaan).toList())
                        + "). Reset akan mengeluarkannya dari kelompok tersebut; konfirmasi untuk melanjutkan."
                );
            }
            // Keanggotaan dihapus lebih dulu: ia bergantung pada baris peserta kelas yang akan dihapus.
            anggotaKelompokRepository.deleteAll(keanggotaan);
            anggotaKelompokRepository.flush();
        }

        pesertaKelasRepository.deleteAll(pilihan);
        return new ResetPilihanResultDTO(
            bersih(mahasiswa.getNpm()),
            mahasiswa.getNama(),
            kodeSemester,
            pilihan.size(),
            keanggotaan.size()
        );
    }

    private List<MahasiswaPilihanAdminDTO> susunBaris(List<Mahasiswa> daftar, String kodeSemester) {
        if (daftar.isEmpty()) {
            return List.of();
        }
        List<String> npms = daftar.stream().map(Mahasiswa::getNpm).toList();

        Map<String, List<PesertaKelas>> pilihanPerNpm = new HashMap<>();
        for (PesertaKelas pk : pesertaKelasRepository.findByNpmInAndSemesterWithDetails(npms, kodeSemester)) {
            pilihanPerNpm.computeIfAbsent(pk.getMahasiswa().getNpm(), n -> new ArrayList<>()).add(pk);
        }

        List<AnggotaKelompok> semuaKeanggotaan =
            anggotaKelompokRepository.findByMahasiswaNpmInAndSemesterWithDetails(npms, kodeSemester);
        Set<Integer> terjadwal = kelompokTerjadwal(semuaKeanggotaan);
        Map<String, AnggotaKelompok> keanggotaanPerKelas = new HashMap<>();
        for (AnggotaKelompok a : semuaKeanggotaan) {
            keanggotaanPerKelas.put(kunci(a.getMahasiswa().getNpm(), a.getKelas().getIdKelas()), a);
        }

        List<MahasiswaPilihanAdminDTO> baris = new ArrayList<>();
        for (Mahasiswa mhs : daftar) {
            List<PilihanKelasAdminDTO> pilihan = pilihanPerNpm.getOrDefault(mhs.getNpm(), List.of()).stream()
                .map(pk -> {
                    Kelas kelas = pk.getKelas();
                    MataKuliah matkul = kelas.getMataKuliahBuka().getMatakuliah();
                    AnggotaKelompok anggota = keanggotaanPerKelas.get(kunci(mhs.getNpm(), kelas.getIdKelas()));
                    return new PilihanKelasAdminDTO(
                        kelas.getIdKelas(),
                        bersih(matkul.getIdMatkul()),
                        matkul.getNama(),
                        matkul.getSks() == null ? 0 : matkul.getSks().intValue(),
                        bersih(kelas.getKodeKelas()),
                        anggota == null ? null : anggota.getKelompok().getNoKelompok().intValue(),
                        anggota != null && terjadwal.contains(anggota.getKelompok().getIdKelompok())
                    );
                })
                .sorted(Comparator.comparing(PilihanKelasAdminDTO::idMatkul).thenComparing(PilihanKelasAdminDTO::kodeKelas))
                .toList();

            int jumlahKelompok = (int) pilihan.stream().filter(p -> p.noKelompok() != null).count();
            baris.add(new MahasiswaPilihanAdminDTO(
                bersih(mhs.getNpm()),
                mhs.getNama(),
                !pilihan.isEmpty(),
                pilihan.size(),
                pilihan.stream().mapToInt(PilihanKelasAdminDTO::sks).sum(),
                jumlahKelompok,
                pilihan.stream().anyMatch(PilihanKelasAdminDTO::presentasiTerjadwal),
                pilihan
            ));
        }
        return baris;
    }

    private Set<Integer> kelompokTerjadwal(List<AnggotaKelompok> keanggotaan) {
        List<Integer> idKelompok = keanggotaan.stream()
            .map(a -> a.getKelompok().getIdKelompok())
            .distinct()
            .toList();
        if (idKelompok.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(presentasiRepository.findKelompokIdsYangTerjadwal(idKelompok));
    }

    private static String labelKeanggotaan(AnggotaKelompok a) {
        MataKuliah matkul = a.getKelas().getMataKuliahBuka().getMatakuliah();
        return bersih(matkul.getIdMatkul()) + " " + matkul.getNama()
            + " kelas " + bersih(a.getKelas().getKodeKelas())
            + " kelompok " + a.getKelompok().getNoKelompok();
    }

    private static String normalisasiStatus(String status) {
        String nilai = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (nilai.isEmpty()) {
            return STATUS_SEMUA;
        }
        if (nilai.equals(STATUS_SEMUA) || nilai.equals(STATUS_SUDAH) || nilai.equals(STATUS_BELUM)) {
            return nilai;
        }
        throw AdminException.badRequest("Filter status tidak valid. Gunakan 'semua', 'sudah', atau 'belum'.");
    }

    // Karakter wildcard LIKE dibuang agar kata kunci selalu dicocokkan apa adanya.
    private static String polaCari(String kataKunci) {
        String q = kataKunci == null ? "" : kataKunci.trim().toLowerCase(Locale.ROOT).replaceAll("[%_\\\\]", "");
        if (q.length() > KATA_KUNCI_MAKS) {
            q = q.substring(0, KATA_KUNCI_MAKS);
        }
        return "%" + q + "%";
    }

    private static String kunci(String npm, Integer idKelas) {
        return npm + "|" + idKelas;
    }

    private static String bersih(String nilai) {
        return nilai == null ? "" : nilai.trim();
    }
}
