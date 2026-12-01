package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.UjianRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Import Jadwal Ujian: tabel {@code ujian}.
 * Kunci alami = (mata kuliah buka, jenis ujian, ruangan): satu ujian dapat memiliki beberapa
 * ruangan, dan perubahan tanggal/jam memperbarui baris yang sama sehingga pilihan pengawas
 * dosen ({@code pengawas_ujian}) tidak ikut terhapus. Mengganti ruangan dianggap ujian di
 * ruangan baru.
 */
@Component
public class JadwalUjianImportHandler implements ImportHandler {

    private record Isian(int baris, String semester, String idMatkul, String jenis, LocalDate tanggal,
                         LocalTime jamMulai, LocalTime jamSelesai, String ruangan) {
        String kunciMkb() {
            return semester + "|" + idMatkul;
        }

        String kunciUjian() {
            return kunciMkb() + "|" + jenis + "|" + ruangan;
        }
    }

    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final UjianRepository ujianRepository;
    private final EntityManager em;

    public JadwalUjianImportHandler(MataKuliahBukaRepository mataKuliahBukaRepository,
                                    UjianRepository ujianRepository, EntityManager em) {
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.ujianRepository = ujianRepository;
        this.em = em;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.JADWAL_UJIAN;
    }

    @Override
    public ImportResultDTO proses(List<ImportRow> baris) {
        ImportErrors errors = new ImportErrors();
        List<Isian> sah = new ArrayList<>();
        Map<String, Integer> barisPerUjian = new HashMap<>();

        for (ImportRow r : baris) {
            String semester = r.semester("semesterAkademik", errors);
            String idMatkul = r.kode("idMatkul", 10, errors);
            String jenis = r.pilihan("jenisUjian", List.of("UTS", "UAS"), errors);
            LocalDate tanggal = r.tanggal("tanggal", errors);
            LocalTime mulai = r.jam("jamMulai", errors);
            LocalTime selesai = r.jam("jamSelesai", errors);
            String ruangan = r.teksWajib("ruangan", 20, errors);

            if (mulai != null && selesai != null && !selesai.isAfter(mulai)) {
                errors.add(r.nomorBaris(), "jamSelesai", "Jam selesai (" + selesai + ") harus setelah jam mulai ("
                    + mulai + ").");
                continue;
            }
            if (semester == null || idMatkul == null || jenis == null || tanggal == null
                || mulai == null || selesai == null || ruangan == null) {
                continue;
            }

            Isian isian = new Isian(r.nomorBaris(), semester, idMatkul, jenis, tanggal, mulai, selesai, ruangan);
            Integer sebelumnya = barisPerUjian.putIfAbsent(isian.kunciUjian(), r.nomorBaris());
            if (sebelumnya != null) {
                errors.add(r.nomorBaris(), "ruangan", jenis + " " + idMatkul + " di ruangan " + ruangan
                    + " sudah ada di baris " + sebelumnya + " pada file yang sama.");
                continue;
            }
            sah.add(isian);
        }

        Set<String> semester = sah.stream().map(Isian::semester).collect(Collectors.toSet());
        Map<String, MataKuliahBuka> mkb = new HashMap<>();
        if (!semester.isEmpty()) {
            for (MataKuliahBuka m : mataKuliahBukaRepository.findAllBySemesterIn(semester)) {
                mkb.put(m.getSemesterAkademik().trim() + "|" + m.getMatakuliah().getIdMatkul().trim(), m);
            }
        }
        for (Isian i : sah) {
            if (!mkb.containsKey(i.kunciMkb())) {
                errors.add(i.baris(), "idMatkul", "Mata kuliah " + i.idMatkul() + " belum dibuka pada semester "
                    + i.semester() + ". Import Mata Kuliah Buka & Kelas terlebih dahulu.");
            }
        }

        // Ujian yang sudah ada: identik dilewati, berbeda ditolak (ID harus baru).
        Map<String, Ujian> ada = new HashMap<>();
        if (!mkb.isEmpty()) {
            Map<Integer, String> kunciPerId = new HashMap<>();
            mkb.forEach((kunci, m) -> kunciPerId.put(m.getIdMatkulBuka(), kunci));
            for (Ujian u : ujianRepository.findAllByIdMatkulBukaIn(kunciPerId.keySet())) {
                String kunciMkb = kunciPerId.get(u.getMataKuliahBuka().getIdMatkulBuka());
                ada.put(kunciMkb + "|" + u.getJenisUjian().trim() + "|" + u.getRuangan(), u);
            }
        }
        for (Isian i : sah) {
            Ujian lama = ada.get(i.kunciUjian());
            if (lama != null && !(lama.getTanggal().equals(i.tanggal())
                && lama.getJamMulai().equals(i.jamMulai())
                && lama.getJamSelesai().equals(i.jamSelesai()))) {
                errors.add(i.baris(), "ruangan", i.jenis() + " " + i.idMatkul() + " semester " + i.semester()
                    + " di ruangan " + i.ruangan() + " sudah terdaftar dengan jadwal berbeda ("
                    + lama.getTanggal() + ", " + lama.getJamMulai() + "-" + lama.getJamSelesai() + "). "
                    + SARAN_ID_BARU);
            }
        }
        errors.throwIfAny();

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            if (ada.containsKey(i.kunciUjian())) {
                hitung.tidakBerubah();
                continue;
            }
            em.persist(new Ujian(null, mkb.get(i.kunciMkb()), i.jenis(), i.tanggal(),
                i.jamMulai(), i.jamSelesai(), i.ruangan()));
            hitung.dibuat();
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }
}
