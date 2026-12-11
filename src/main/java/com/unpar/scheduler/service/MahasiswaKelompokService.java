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
import java.util.Optional;
import java.util.Set;

// Mengelola daftar kelas semester terbaru yang diambil mahasiswa serta gabung/keluar kelompok tugas besar.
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
                mahasiswa.getNama(),
                npmBersih,
                null,
                semesterLabel,
                List.of()
            );
        }

        List<PesertaKelas> pesertaSemesterIni = pesertaKelasRepository
            .findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semesterTerbaru);

        List<Kelas> kelasTerurut = new ArrayList<>();
        for (PesertaKelas peserta : pesertaSemesterIni) {
            kelasTerurut.add(peserta.getKelas());
        }
        kelasTerurut.sort(
            Comparator.comparing((Kelas k) -> k.getMataKuliahBuka().getMatakuliah().getIdMatkul())
                .thenComparing(Kelas::getKodeKelas)
        );

        List<KelasDiambilItemDTO> daftarKelas = new ArrayList<>();
        for (Kelas kelas : kelasTerurut) {
            MataKuliah mk = kelas.getMataKuliahBuka().getMatakuliah();
            String label = mk.getIdMatkul() + " - " + mk.getNama() + " (Kelas " + kelas.getKodeKelas() + ")";
            daftarKelas.add(new KelasDiambilItemDTO(
                kelas.getIdKelas(),
                mk.getIdMatkul(),
                mk.getNama(),
                kelas.getKodeKelas(),
                label
            ));
        }

        return new KelompokMataKuliahResponseDTO(
            mahasiswa.getNama(),
            npmBersih,
            semesterTerbaru,
            semesterLabel,
            daftarKelas
        );
    }

    @Transactional(readOnly = true)
    public DaftarKelompokKelasResponseDTO getDaftarKelompok(Mahasiswa mahasiswa, Integer idKelas) {
        if (idKelas == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Parameter idKelas wajib diisi.");
        }

        String semesterTerbaru = ambilSemesterTerbaruWajib();

        Optional<Kelas> kelasOpt = kelasRepository.findByIdWithDetails(idKelas);
        if (kelasOpt.isEmpty()) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Kelas tidak ditemukan.");
        }
        Kelas kelas = kelasOpt.get();
        pastikanKelasSemesterTerbaru(kelas, semesterTerbaru);

        if (!pesertaKelasRepository.existsByMahasiswa_NpmAndKelas_IdKelas(mahasiswa.getNpm(), idKelas)) {
            throw new MahasiswaException(HttpStatus.FORBIDDEN, "Anda tidak terdaftar sebagai peserta pada kelas ini.");
        }

        MataKuliah mk = kelas.getMataKuliahBuka().getMatakuliah();
        List<Kelompok> kelompokList = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        if (kelompokList.isEmpty()) {
            return new DaftarKelompokKelasResponseDTO(
                kelas.getIdKelas(), mk.getIdMatkul(), mk.getNama(), kelas.getKodeKelas(), null, null, List.of()
            );
        }

        List<Integer> kelompokIds = new ArrayList<>();
        for (Kelompok kelompok : kelompokList) {
            kelompokIds.add(kelompok.getIdKelompok());
        }

        Map<Integer, List<AnggotaKelompok>> anggotaByKelompok = new HashMap<>();
        List<AnggotaKelompok> semuaAnggota = anggotaKelompokRepository.findByKelompokIdsWithMahasiswa(kelompokIds);
        for (AnggotaKelompok ak : semuaAnggota) {
            Integer idKelompok = ak.getKelompok().getIdKelompok();
            List<AnggotaKelompok> daftar = anggotaByKelompok.get(idKelompok);
            if (daftar == null) {
                daftar = new ArrayList<>();
                anggotaByKelompok.put(idKelompok, daftar);
            }
            daftar.add(ak);
        }

        Set<Integer> terjadwalIds = new HashSet<>();
        presentasiRepository.findByKelasIdWithDetails(idKelas)
            .forEach(p -> terjadwalIds.add(p.getKelompok().getIdKelompok()));

        String npmAktif = mahasiswa.getNpm().trim();
        Integer idKelompokTerdaftar = null;
        Short noKelompokTerdaftar = null;
        List<KelompokTersediaDTO> hasil = new ArrayList<>(kelompokList.size());

        for (Kelompok kelompok : kelompokList) {
            List<AnggotaKelompok> anggotaMentah = anggotaByKelompok.getOrDefault(kelompok.getIdKelompok(), List.of());
            List<AnggotaKelompokItemDTO> daftarAnggota = new ArrayList<>();
            for (AnggotaKelompok ak : anggotaMentah) {
                daftarAnggota.add(toAnggotaItem(ak, npmAktif));
            }
            daftarAnggota.sort(
                Comparator.comparing(AnggotaKelompokItemDTO::isCurrentUser).reversed()
                    .thenComparing(AnggotaKelompokItemDTO::nama, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(AnggotaKelompokItemDTO::npm)
            );

            int jumlahAnggota = daftarAnggota.size();
            int batasKapasitas;
            if (kelompok.getKapasitas() == null) {
                batasKapasitas = 0;
            } else {
                batasKapasitas = kelompok.getKapasitas();
            }

            boolean isAnggotaSaya = false;
            for (AnggotaKelompokItemDTO anggota : daftarAnggota) {
                if (anggota.isCurrentUser()) {
                    isAnggotaSaya = true;
                    break;
                }
            }
            boolean isPenuh = jumlahAnggota >= batasKapasitas;
            boolean sudahTerjadwal = terjadwalIds.contains(kelompok.getIdKelompok());

            if (isAnggotaSaya) {
                idKelompokTerdaftar = kelompok.getIdKelompok();
                noKelompokTerdaftar = kelompok.getNoKelompok();
            }

            String statusLabel;
            if (isAnggotaSaya) {
                statusLabel = STATUS_KELOMPOK_ANDA;
            } else if (isPenuh) {
                statusLabel = STATUS_PENUH;
            } else {
                statusLabel = STATUS_TERSEDIA;
            }

            hasil.add(new KelompokTersediaDTO(
                kelompok.getIdKelompok(),
                kelompok.getNoKelompok(),
                kelompok.getTopik(),
                kelompok.getKapasitas(),
                jumlahAnggota,
                kelompok.getDurasiPresentasi(),
                sudahTerjadwal,
                isAnggotaSaya,
                isPenuh,
                statusLabel,
                daftarAnggota
            ));
        }

        return new DaftarKelompokKelasResponseDTO(
            kelas.getIdKelas(), mk.getIdMatkul(), mk.getNama(), kelas.getKodeKelas(),
            idKelompokTerdaftar, noKelompokTerdaftar, hasil
        );
    }

    @Transactional
    public DaftarKelompokKelasResponseDTO gabungKelompok(Mahasiswa mahasiswa, Integer idKelompok) {
        if (idKelompok == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Kelompok tidak valid.");
        }

        String semesterTerbaru = ambilSemesterTerbaruWajib();

        Optional<Kelompok> kelompokOpt = kelompokRepository.findByIdForUpdate(idKelompok);
        if (kelompokOpt.isEmpty()) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Kelompok tidak ditemukan.");
        }
        Kelompok kelompok = kelompokOpt.get();
        pastikanKelasSemesterTerbaru(kelompok.getKelas(), semesterTerbaru);

        Integer idKelas = kelompok.getKelas().getIdKelas();
        if (!pesertaKelasRepository.existsByMahasiswa_NpmAndKelas_IdKelas(mahasiswa.getNpm(), idKelas)) {
            throw new MahasiswaException(HttpStatus.FORBIDDEN, "Anda tidak terdaftar sebagai peserta pada kelas ini.");
        }

        if (anggotaKelompokRepository.existsByMahasiswa_NpmAndKelas_IdKelas(mahasiswa.getNpm(), idKelas)) {
            throw new MahasiswaException(HttpStatus.CONFLICT, "Anda sudah tergabung dalam kelompok pada kelas ini.");
        }

        long jumlahSaatIni = anggotaKelompokRepository.countByKelompok_IdKelompok(idKelompok);
        int kapasitas;
        if (kelompok.getKapasitas() == null) {
            kapasitas = 0;
        } else {
            kapasitas = kelompok.getKapasitas();
        }
        if (jumlahSaatIni >= kapasitas) {
            throw new MahasiswaException(HttpStatus.CONFLICT, "Kuota kelompok sudah penuh.");
        }

        anggotaKelompokRepository.saveAndFlush(new AnggotaKelompok(null, mahasiswa, kelompok, kelompok.getKelas()));
        return getDaftarKelompok(mahasiswa, idKelas);
    }

    @Transactional
    public DaftarKelompokKelasResponseDTO keluarKelompok(Mahasiswa mahasiswa, Integer idKelompok) {
        if (idKelompok == null) {
            throw new MahasiswaException(HttpStatus.BAD_REQUEST, "Kelompok tidak valid.");
        }

        String semesterTerbaru = ambilSemesterTerbaruWajib();

        Optional<Kelompok> kelompokOpt = kelompokRepository.findByIdForUpdate(idKelompok);
        if (kelompokOpt.isEmpty()) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Kelompok tidak ditemukan.");
        }
        Kelompok kelompok = kelompokOpt.get();
        pastikanKelasSemesterTerbaru(kelompok.getKelas(), semesterTerbaru);

        Optional<AnggotaKelompok> keanggotaanOpt = anggotaKelompokRepository
            .findByMahasiswa_NpmAndKelompok_IdKelompok(mahasiswa.getNpm(), idKelompok);
        if (keanggotaanOpt.isEmpty()) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Anda bukan anggota kelompok ini.");
        }
        AnggotaKelompok keanggotaan = keanggotaanOpt.get();

        if (presentasiRepository.existsByKelompok_IdKelompok(idKelompok)) {
            throw new MahasiswaException(HttpStatus.CONFLICT,
                "Tidak dapat keluar karena jadwal presentasi kelompok sudah ditetapkan oleh dosen.");
        }

        anggotaKelompokRepository.delete(keanggotaan);
        anggotaKelompokRepository.flush();
        return getDaftarKelompok(mahasiswa, kelompok.getKelas().getIdKelas());
    }

    private String ambilSemesterTerbaru() {
        Optional<String> hasilSemester = kelasRepository.findLatestSemesterOverall();
        if (hasilSemester.isEmpty()) {
            return null;
        }
        String nilaiSemester = hasilSemester.get();
        if (nilaiSemester == null) {
            return null;
        }
        String semesterTerbaru = nilaiSemester.trim();
        if (semesterTerbaru.isEmpty()) {
            return null;
        }
        return semesterTerbaru;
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
