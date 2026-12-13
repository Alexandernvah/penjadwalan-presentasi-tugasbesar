package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.mahasiswa.AnggotaKelompokItemDTO;
import com.unpar.scheduler.dto.mahasiswa.DaftarKelompokKelasResponseDTO;
import com.unpar.scheduler.dto.mahasiswa.KelasDiambilItemDTO;
import com.unpar.scheduler.dto.mahasiswa.KelompokMataKuliahResponseDTO;
import com.unpar.scheduler.dto.mahasiswa.KelompokTersediaDTO;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KelompokRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;


@Service
public class MahasiswaKelompokService {

    static final String STATUS_KELOMPOK_ANDA = "Kelompok Anda";
    static final String STATUS_PENUH = "Penuh";
    static final String STATUS_TERSEDIA = "Tersedia";

    private final PesertaKelasRepository pesertaKelasRepository;
    private final KelasRepository kelasRepository;
    private final KelompokRepository kelompokRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final PresentasiRepository presentasiRepository;

    public MahasiswaKelompokService(
        PesertaKelasRepository pesertaKelasRepository,
        KelasRepository kelasRepository,
        KelompokRepository kelompokRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        PresentasiRepository presentasiRepository
    ) {
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.kelasRepository = kelasRepository;
        this.kelompokRepository = kelompokRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.presentasiRepository = presentasiRepository;
    }

    @Transactional(readOnly = true)
    public KelompokMataKuliahResponseDTO getMataKuliahDiambil(Mahasiswa mahasiswa) {
        String npmBersih = mahasiswa.getNpm().trim();
        String semesterTerbaru = ambilSemesterTerbaru();
        String semesterLabel = SemesterAkademikResolver.formatSemesterDropdownLabel(semesterTerbaru);
        if (semesterTerbaru == null) {
            return new KelompokMataKuliahResponseDTO(
                mahasiswa.getNama(), npmBersih, null, semesterLabel, List.of()
            );
        }

        List<PesertaKelas> pesertaSemesterIni = pesertaKelasRepository
            .findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semesterTerbaru);
        List<KelasDiambilItemDTO> daftarKelas = susunDaftarKelasDiambil(pesertaSemesterIni);

        return new KelompokMataKuliahResponseDTO(
            mahasiswa.getNama(), npmBersih, semesterTerbaru, semesterLabel, daftarKelas
        );
    }

    private List<KelasDiambilItemDTO> susunDaftarKelasDiambil(List<PesertaKelas> pesertaSemesterIni) {
        List<Kelas> kelasTerurut = new ArrayList<>();
        for (PesertaKelas peserta : pesertaSemesterIni) {
            kelasTerurut.add(peserta.getKelas());
        }
        kelasTerurut.sort(
            Comparator.comparing(MahasiswaKelompokService::kodeMataKuliah)
                .thenComparing(Kelas::getKodeKelas)
        );

        List<KelasDiambilItemDTO> daftarKelas = new ArrayList<>();
        for (Kelas kelas : kelasTerurut) {
            MataKuliah mataKuliah = kelas.getMataKuliahBuka().getMatakuliah();
            String label = mataKuliah.getIdMatkul() + " - " + mataKuliah.getNama()
                + " (Kelas " + kelas.getKodeKelas() + ")";
            daftarKelas.add(new KelasDiambilItemDTO(
                kelas.getIdKelas(), mataKuliah.getIdMatkul(), mataKuliah.getNama(), kelas.getKodeKelas(), label
            ));
        }
        return daftarKelas;
    }

    private static String kodeMataKuliah(Kelas kelas) {
        return kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul();
    }

    @Transactional(readOnly = true)
    public DaftarKelompokKelasResponseDTO getDaftarKelompok(Mahasiswa mahasiswa, Integer idKelas) {
        Kelas kelas = muatKelasPesertaSemesterTerbaru(mahasiswa, idKelas);
        MataKuliah mataKuliah = kelas.getMataKuliahBuka().getMatakuliah();
        List<Kelompok> kelompokList = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        if (kelompokList.isEmpty()) {
            return new DaftarKelompokKelasResponseDTO(
                kelas.getIdKelas(), mataKuliah.getIdMatkul(), mataKuliah.getNama(), kelas.getKodeKelas(),
                null, null, List.of()
            );
        }

        Map<Integer, List<AnggotaKelompok>> anggotaPerKelompok = kelompokanAnggota(kelompokList);
        Set<Integer> kelompokTerjadwal = idKelompokTerjadwal(idKelas);
        String npmAktif = mahasiswa.getNpm().trim();

        Integer idKelompokTerdaftar = null;
        Short noKelompokTerdaftar = null;
        List<KelompokTersediaDTO> daftarKelompok = new ArrayList<>(kelompokList.size());
        for (Kelompok kelompok : kelompokList) {
            List<AnggotaKelompok> anggota = anggotaPerKelompok.getOrDefault(kelompok.getIdKelompok(), List.of());
            KelompokTersediaDTO kelompokTersedia = buatKelompokTersedia(
                kelompok, anggota, npmAktif, kelompokTerjadwal.contains(kelompok.getIdKelompok())
            );
            if (kelompokTersedia.isAnggotaSaya()) {
                idKelompokTerdaftar = kelompok.getIdKelompok();
                noKelompokTerdaftar = kelompok.getNoKelompok();
            }
            daftarKelompok.add(kelompokTersedia);
        }

        return new DaftarKelompokKelasResponseDTO(
            kelas.getIdKelas(), mataKuliah.getIdMatkul(), mataKuliah.getNama(), kelas.getKodeKelas(),
            idKelompokTerdaftar, noKelompokTerdaftar, daftarKelompok
        );
    }

    private Kelas muatKelasPesertaSemesterTerbaru(Mahasiswa mahasiswa, Integer idKelas) {
        if (idKelas == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Parameter idKelas wajib diisi.");
        }
        String semesterTerbaru = ambilSemesterTerbaruWajib();
        Kelas kelas = kelasRepository.findByIdWithDetails(idKelas)
            .orElseThrow(() -> new MahasiswaException(HttpStatus.NOT_FOUND, "Kelas tidak ditemukan."));
        pastikanKelasSemesterTerbaru(kelas, semesterTerbaru);
        pastikanPesertaKelas(mahasiswa, idKelas);
        return kelas;
    }

    @Transactional
    public DaftarKelompokKelasResponseDTO gabungKelompok(Mahasiswa mahasiswa, Integer idKelompok) {
        Kelompok kelompok = kunciKelompokSemesterTerbaru(idKelompok);
        Integer idKelas = kelompok.getKelas().getIdKelas();
        pastikanPesertaKelas(mahasiswa, idKelas);

        if (anggotaKelompokRepository.existsByMahasiswa_NpmAndKelas_IdKelas(mahasiswa.getNpm(), idKelas)) {
            throw new MahasiswaException(HttpStatus.CONFLICT, "Anda sudah tergabung dalam kelompok pada kelas ini.");
        }

        long jumlahSaatIni = anggotaKelompokRepository.countByKelompok_IdKelompok(idKelompok);
        if (jumlahSaatIni >= kapasitas(kelompok)) {
            throw new MahasiswaException(HttpStatus.CONFLICT, "Kuota kelompok sudah penuh.");
        }

        anggotaKelompokRepository.saveAndFlush(new AnggotaKelompok(null, mahasiswa, kelompok, kelompok.getKelas()));
        return getDaftarKelompok(mahasiswa, idKelas);
    }

    @Transactional
    public DaftarKelompokKelasResponseDTO keluarKelompok(Mahasiswa mahasiswa, Integer idKelompok) {
        Kelompok kelompok = kunciKelompokSemesterTerbaru(idKelompok);

        AnggotaKelompok keanggotaan = anggotaKelompokRepository
            .findByMahasiswa_NpmAndKelompok_IdKelompok(mahasiswa.getNpm(), idKelompok)
            .orElseThrow(() -> new MahasiswaException(HttpStatus.NOT_FOUND, "Anda bukan anggota kelompok ini."));

        if (presentasiRepository.existsByKelompok_IdKelompok(idKelompok)) {
            throw new MahasiswaException(HttpStatus.CONFLICT,
                "Tidak dapat keluar karena jadwal presentasi kelompok sudah ditetapkan oleh dosen.");
        }

        anggotaKelompokRepository.delete(keanggotaan);
        anggotaKelompokRepository.flush();
        return getDaftarKelompok(mahasiswa, kelompok.getKelas().getIdKelas());
    }

    private Kelompok kunciKelompokSemesterTerbaru(Integer idKelompok) {
        if (idKelompok == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Kelompok tidak valid.");
        }

        String semesterTerbaru = ambilSemesterTerbaruWajib();
        Kelompok kelompok = kelompokRepository.findByIdForUpdate(idKelompok)
            .orElseThrow(() -> new MahasiswaException(HttpStatus.NOT_FOUND, "Kelompok tidak ditemukan."));
        pastikanKelasSemesterTerbaru(kelompok.getKelas(), semesterTerbaru);
        return kelompok;
    }

    private void pastikanPesertaKelas(Mahasiswa mahasiswa, Integer idKelas) {
        if (!pesertaKelasRepository.existsByMahasiswa_NpmAndKelas_IdKelas(mahasiswa.getNpm(), idKelas)) {
            throw new MahasiswaException(HttpStatus.FORBIDDEN, "Anda tidak terdaftar sebagai peserta pada kelas ini.");
        }
    }

    private Map<Integer, List<AnggotaKelompok>> kelompokanAnggota(List<Kelompok> kelompokList) {
        List<Integer> kelompokIds = new ArrayList<>();
        for (Kelompok kelompok : kelompokList) {
            kelompokIds.add(kelompok.getIdKelompok());
        }

        Map<Integer, List<AnggotaKelompok>> anggotaPerKelompok = new HashMap<>();
        for (AnggotaKelompok anggota : anggotaKelompokRepository.findByKelompokIdsWithMahasiswa(kelompokIds)) {
            anggotaPerKelompok
                .computeIfAbsent(anggota.getKelompok().getIdKelompok(), id -> new ArrayList<>())
                .add(anggota);
        }
        return anggotaPerKelompok;
    }

    private Set<Integer> idKelompokTerjadwal(Integer idKelas) {
        Set<Integer> terjadwal = new HashSet<>();
        presentasiRepository.findByKelasIdWithDetails(idKelas)
            .forEach(presentasi -> terjadwal.add(presentasi.getKelompok().getIdKelompok()));
        return terjadwal;
    }

    private KelompokTersediaDTO buatKelompokTersedia(
        Kelompok kelompok,
        List<AnggotaKelompok> anggota,
        String npmAktif,
        boolean sudahTerjadwal
    ) {
        List<AnggotaKelompokItemDTO> daftarAnggota = new ArrayList<>();
        for (AnggotaKelompok ak : anggota) {
            daftarAnggota.add(toAnggotaItem(ak, npmAktif));
        }
        daftarAnggota.sort(
            Comparator.comparing(AnggotaKelompokItemDTO::isCurrentUser).reversed()
                .thenComparing(AnggotaKelompokItemDTO::nama, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(AnggotaKelompokItemDTO::npm)
        );

        int jumlahAnggota = daftarAnggota.size();
        boolean isAnggotaSaya = daftarAnggota.stream().anyMatch(AnggotaKelompokItemDTO::isCurrentUser);
        boolean isPenuh = jumlahAnggota >= kapasitas(kelompok);

        return new KelompokTersediaDTO(
            kelompok.getIdKelompok(),
            kelompok.getNoKelompok(),
            kelompok.getTopik(),
            kelompok.getKapasitas(),
            jumlahAnggota,
            kelompok.getDurasiPresentasi(),
            sudahTerjadwal,
            isAnggotaSaya,
            isPenuh,
            statusLabel(isAnggotaSaya, isPenuh),
            daftarAnggota
        );
    }

    private static String statusLabel(boolean isAnggotaSaya, boolean isPenuh) {
        if (isAnggotaSaya) {
            return STATUS_KELOMPOK_ANDA;
        }
        if (isPenuh) {
            return STATUS_PENUH;
        }
        return STATUS_TERSEDIA;
    }

    private static int kapasitas(Kelompok kelompok) {
        if (kelompok.getKapasitas() == null) {
            return 0;
        }
        return kelompok.getKapasitas();
    }

    private String ambilSemesterTerbaru() {
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(semester -> !semester.isEmpty())
            .orElse(null);
    }

    private String ambilSemesterTerbaruWajib() {
        String semesterTerbaru = ambilSemesterTerbaru();
        if (semesterTerbaru == null) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Belum ada semester aktif.");
        }
        return semesterTerbaru;
    }

    private static void pastikanKelasSemesterTerbaru(Kelas kelas, String semesterTerbaru) {
        if (kelas == null || kelas.getMataKuliahBuka() == null || kelas.getMataKuliahBuka().getSemesterAkademik() == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Kelas bukan bagian dari semester aktif terbaru.");
        }
        String semesterKelas = kelas.getMataKuliahBuka().getSemesterAkademik().trim();
        if (!semesterTerbaru.equals(semesterKelas)) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Kelas bukan bagian dari semester aktif terbaru.");
        }
    }

    private static AnggotaKelompokItemDTO toAnggotaItem(AnggotaKelompok ak, String npmAktif) {
        String npmAnggota = ak.getMahasiswa().getNpm().trim();
        return new AnggotaKelompokItemDTO(npmAnggota, ak.getMahasiswa().getNama(), npmAnggota.equals(npmAktif));
    }
}
