package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.mahasiswa.KelasTersediaDTO;
import com.unpar.scheduler.dto.mahasiswa.MataKuliahTersediaDTO;
import com.unpar.scheduler.dto.mahasiswa.MatkulMahasiswaResponseDTO;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.PesertaKelas;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

// Menyusun daftar mata kuliah semester terbaru untuk mahasiswa dan mengunci pilihan per semester.
@Service
public class MahasiswaMatkulService {

    private final KelasRepository kelasRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final MahasiswaRepository mahasiswaRepository;
    private final NamaDosenPengajarResolver namaDosenPengajarResolver;

    public MahasiswaMatkulService(
        KelasRepository kelasRepository,
        PesertaKelasRepository pesertaKelasRepository,
        MahasiswaRepository mahasiswaRepository,
        NamaDosenPengajarResolver namaDosenPengajarResolver
    ) {
        this.kelasRepository = kelasRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.mahasiswaRepository = mahasiswaRepository;
        this.namaDosenPengajarResolver = namaDosenPengajarResolver;
    }

    @Transactional(readOnly = true)
    public MatkulMahasiswaResponseDTO getMatkulTersedia(Mahasiswa mahasiswa) {
        String semesterTerbaru = ambilSemesterTerbaru();
        if (semesterTerbaru == null) {
            return new MatkulMahasiswaResponseDTO(
                mahasiswa.getNama(),
                mahasiswa.getNpm().trim(),
                SemesterAkademikResolver.formatSemesterLabel(null),
                false,
                List.of()
            );
        }
        return susunResponse(mahasiswa, semesterTerbaru);
    }

    @Transactional
    public MatkulMahasiswaResponseDTO simpanMatkul(Mahasiswa mahasiswa, List<Integer> idKelasDipilih) {
        String semesterTerbaru = ambilSemesterTerbaru();
        if (semesterTerbaru == null) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Belum ada semester aktif.");
        }

        // Kunci baris mahasiswa dulu agar submit ganda menunggu lalu ditolak oleh pengecekan kunci di bawah.
        Optional<Mahasiswa> mahasiswaTerkunci = mahasiswaRepository.findByNpmForUpdate(mahasiswa.getNpm());
        if (mahasiswaTerkunci.isEmpty()) {
            throw new MahasiswaException(HttpStatus.NOT_FOUND, "Data mahasiswa tidak ditemukan.");
        }

        List<PesertaKelas> kelasSudahDiambilSemesterIni = pesertaKelasRepository
            .findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semesterTerbaru);
        boolean isLocked;
        if (kelasSudahDiambilSemesterIni.isEmpty()) {
            isLocked = false;
        } else {
            isLocked = true;
        }

        if (isLocked) {
            throw new MahasiswaException(
                HttpStatus.CONFLICT,
                "Mata kuliah telah dikunci. Hubungi Admin Program Studi jika terdapat kesalahan pengisian data."
            );
        }

        List<Kelas> kelasDipilih = validasiPilihan(idKelasDipilih, semesterTerbaru);
        List<PesertaKelas> pesertaBaru = new ArrayList<>();
        for (Kelas kelas : kelasDipilih) {
            pesertaBaru.add(new PesertaKelas(null, mahasiswa, kelas));
        }
        pesertaKelasRepository.saveAll(pesertaBaru);

        return susunResponse(mahasiswa, semesterTerbaru);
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

    private List<Kelas> validasiPilihan(List<Integer> idKelasDipilih, String semesterTerbaru) {
        if (idKelasDipilih == null || idKelasDipilih.isEmpty()) {
            throw badRequest("Pilih minimal satu mata kuliah beserta kelasnya.");
        }

        Set<Integer> daftarIdKelas = new LinkedHashSet<>();
        for (Integer idKelas : idKelasDipilih) {
            if (idKelas == null) {
                throw badRequest("Pilih minimal satu mata kuliah beserta kelasnya.");
            }
            if (!daftarIdKelas.add(idKelas)) {
                throw badRequest("Kelas yang sama dipilih lebih dari satu kali.");
            }
        }

        List<Kelas> kelasDipilih = kelasRepository.findByIdsAndSemesterWithDetails(daftarIdKelas, semesterTerbaru);
        if (kelasDipilih.size() != daftarIdKelas.size()) {
            throw badRequest("Ada kelas yang dipilih tidak ditemukan atau bukan bagian dari semester terbaru.");
        }

        Set<Integer> matkulBukaTerpakai = new HashSet<>();
        for (Kelas kelas : kelasDipilih) {
            String semesterKelas = kelas.getMataKuliahBuka().getSemesterAkademik().trim();
            if (!semesterTerbaru.equals(semesterKelas)) {
                throw badRequest("Kelas yang dipilih bukan bagian dari semester terbaru.");
            }
            Integer idMatkulBuka = kelas.getMataKuliahBuka().getIdMatkulBuka();
            if (!matkulBukaTerpakai.add(idMatkulBuka)) {
                throw badRequest("Satu mata kuliah hanya boleh dipilih satu kelas.");
            }
        }
        return kelasDipilih;
    }

    private MatkulMahasiswaResponseDTO susunResponse(Mahasiswa mahasiswa, String semesterTerbaru) {
        List<Kelas> semuaKelas = kelasRepository.findBySemester(semesterTerbaru);
        List<PesertaKelas> kelasSudahDiambilSemesterIni = pesertaKelasRepository
            .findByNpmAndSemesterWithDetails(mahasiswa.getNpm(), semesterTerbaru);

        boolean isLocked;
        if (kelasSudahDiambilSemesterIni.isEmpty()) {
            isLocked = false;
        } else {
            isLocked = true;
        }

        Set<Integer> kelasTerpilih = new HashSet<>();
        for (PesertaKelas peserta : kelasSudahDiambilSemesterIni) {
            kelasTerpilih.add(peserta.getKelas().getIdKelas());
        }

        Map<Integer, String> dosenPerKelas = namaDosenPengajarResolver.resolve(semuaKelas);

        Map<String, List<Kelas>> kelasPerMatkul = new TreeMap<>();
        for (Kelas kelas : semuaKelas) {
            String kodeMatkul = kelas.getMataKuliahBuka().getMatakuliah().getIdMatkul();
            List<Kelas> kelompokKelas = kelasPerMatkul.get(kodeMatkul);
            if (kelompokKelas == null) {
                kelompokKelas = new ArrayList<>();
                kelasPerMatkul.put(kodeMatkul, kelompokKelas);
            }
            kelompokKelas.add(kelas);
        }

        List<MataKuliahTersediaDTO> daftarMataKuliah = new ArrayList<>();
        for (List<Kelas> daftarKelas : kelasPerMatkul.values()) {
            Kelas contoh = daftarKelas.get(0);
            MataKuliah matkul = contoh.getMataKuliahBuka().getMatakuliah();
            List<KelasTersediaDTO> opsiKelas = new ArrayList<>();
            for (Kelas kelas : daftarKelas) {
                String namaDosen = dosenPerKelas.getOrDefault(
                    kelas.getIdKelas(),
                    NamaDosenPengajarResolver.TANPA_DOSEN
                );
                boolean dipilih = kelasTerpilih.contains(kelas.getIdKelas());
                opsiKelas.add(new KelasTersediaDTO(
                    kelas.getIdKelas(),
                    kelas.getKodeKelas(),
                    namaDosen,
                    dipilih
                ));
            }
            daftarMataKuliah.add(new MataKuliahTersediaDTO(
                contoh.getMataKuliahBuka().getIdMatkulBuka(),
                matkul.getIdMatkul(),
                matkul.getNama(),
                opsiKelas
            ));
        }

        return new MatkulMahasiswaResponseDTO(
            mahasiswa.getNama(),
            mahasiswa.getNpm().trim(),
            SemesterAkademikResolver.formatSemesterLabel(semesterTerbaru),
            isLocked,
            daftarMataKuliah
        );
    }

    private static MahasiswaException badRequest(String pesan) {
        return new MahasiswaException(HttpStatus.BAD_REQUEST, pesan);
    }
}
