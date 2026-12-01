package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Import Jadwal Kuliah Reguler: tabel {@code kuliah}.
 * Kunci alami sesi = (kelas, hari, jamMulai); import ulang memperbarui sesi yang sama
 * (dosen, jam selesai, ruangan, tipe) alih-alih membuat baris ganda.
 */
@Component
public class JadwalKuliahImportHandler implements ImportHandler {

    private record Isian(int baris, String semester, String idMatkul, String kodeKelas, String pengajar,
                         short hari, LocalTime jamMulai, LocalTime jamSelesai, String ruangan, String tipe) {
        String kunciKelas() {
            return semester + "|" + idMatkul + "|" + kodeKelas;
        }

        String kunciSesi() {
            return kunciKelas() + "|" + hari + "|" + jamMulai;
        }
    }

    private static boolean sama(Kuliah lama, Isian i) {
        return lama.getDosenPengajar().getNomorIndukDosen().trim().equals(i.pengajar())
            && lama.getJamSelesai().equals(i.jamSelesai())
            && lama.getRuangan().equals(i.ruangan())
            && lama.getTipePertemuan().equals(i.tipe());
    }

    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final DosenRepository dosenRepository;
    private final EntityManager em;

    public JadwalKuliahImportHandler(KelasRepository kelasRepository, KuliahRepository kuliahRepository,
                                     DosenRepository dosenRepository, EntityManager em) {
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.dosenRepository = dosenRepository;
        this.em = em;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.JADWAL_KULIAH;
    }

    @Override
    public ImportResultDTO proses(List<ImportRow> baris) {
        ImportErrors errors = new ImportErrors();
        List<Isian> sah = new ArrayList<>();
        Map<String, Integer> barisPerSesi = new HashMap<>();

        for (ImportRow r : baris) {
            String semester = r.semester("semesterAkademik", errors);
            String idMatkul = r.kode("idMatkul", 10, errors);
            String kodeKelas = r.kodeKelas("kodeKelas", errors);
            String pengajar = r.identitas("nomorIndukPengajar", errors);
            Short hari = r.hari("hari", errors);
            LocalTime mulai = r.jam("jamMulai", errors);
            LocalTime selesai = r.jam("jamSelesai", errors);
            String ruangan = r.teksWajib("ruangan", 20, errors);
            String tipe = r.teksWajib("tipePertemuan", 20, errors);

            if (mulai != null && selesai != null && !selesai.isAfter(mulai)) {
                errors.add(r.nomorBaris(), "jamSelesai", "Jam selesai (" + selesai + ") harus setelah jam mulai ("
                    + mulai + ").");
                continue;
            }
            if (semester == null || idMatkul == null || kodeKelas == null || pengajar == null || hari == null
                || mulai == null || selesai == null || ruangan == null || tipe == null) {
                continue;
            }

            Isian isian = new Isian(r.nomorBaris(), semester, idMatkul, kodeKelas, pengajar,
                hari, mulai, selesai, ruangan, tipe);
            Integer sebelumnya = barisPerSesi.putIfAbsent(isian.kunciSesi(), r.nomorBaris());
            if (sebelumnya != null) {
                errors.add(r.nomorBaris(), "jamMulai", "Sesi kelas " + kodeKelas + " " + idMatkul
                    + " pada hari dan jam mulai yang sama sudah ada di baris " + sebelumnya + ".");
                continue;
            }
            sah.add(isian);
        }

        Set<String> semester = sah.stream().map(Isian::semester).collect(Collectors.toSet());
        Map<String, Kelas> kelas = new HashMap<>();
        if (!semester.isEmpty()) {
            for (Kelas k : kelasRepository.findAllWithMatkulBySemesterIn(semester)) {
                MataKuliahBuka m = k.getMataKuliahBuka();
                kelas.put(m.getSemesterAkademik().trim() + "|" + m.getMatakuliah().getIdMatkul().trim()
                    + "|" + k.getKodeKelas().trim(), k);
            }
        }
        Map<String, Dosen> dosen = sah.isEmpty() ? Map.of() : dosenRepository
            .findAllById(sah.stream().map(Isian::pengajar).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), d -> d));

        for (Isian i : sah) {
            if (!kelas.containsKey(i.kunciKelas())) {
                errors.add(i.baris(), "kodeKelas", "Kelas " + i.kodeKelas() + " mata kuliah " + i.idMatkul()
                    + " semester " + i.semester() + " belum terdaftar. Import Mata Kuliah Buka & Kelas terlebih dahulu.");
            }
            if (!dosen.containsKey(i.pengajar())) {
                errors.add(i.baris(), "nomorIndukPengajar", "Dosen pengajar '" + i.pengajar()
                    + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
        }

        // Sesi yang sudah ada: identik dilewati, berbeda ditolak (ID harus baru).
        Map<String, Kuliah> sesiAda = new HashMap<>();
        if (!kelas.isEmpty()) {
            Set<Integer> idKelas = kelas.values().stream().map(Kelas::getIdKelas).collect(Collectors.toSet());
            Map<Integer, String> kunciPerId = new HashMap<>();
            kelas.forEach((kunci, k) -> kunciPerId.put(k.getIdKelas(), kunci));
            for (Kuliah k : kuliahRepository.findAllByIdKelasIn(idKelas)) {
                String kunciKelas = kunciPerId.get(k.getKelas().getIdKelas());
                sesiAda.put(kunciKelas + "|" + k.getHari() + "|" + k.getJamMulai(), k);
            }
        }
        for (Isian i : sah) {
            Kuliah lama = sesiAda.get(i.kunciSesi());
            if (lama != null && !sama(lama, i)) {
                errors.add(i.baris(), "jamMulai", "Sesi kelas " + i.kodeKelas() + " " + i.idMatkul()
                    + " pada hari " + i.hari() + " jam " + i.jamMulai() + " sudah terdaftar dengan data berbeda ("
                    + lama.getDosenPengajar().getNomorIndukDosen().trim() + ", " + lama.getJamMulai() + "-"
                    + lama.getJamSelesai() + ", " + lama.getRuangan() + ", " + lama.getTipePertemuan() + "). "
                    + SARAN_ID_BARU);
            }
        }
        errors.throwIfAny();

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            if (sesiAda.containsKey(i.kunciSesi())) {
                hitung.tidakBerubah();
                continue;
            }
            em.persist(new Kuliah(null, kelas.get(i.kunciKelas()), dosen.get(i.pengajar()),
                i.hari(), i.jamMulai(), i.jamSelesai(), i.ruangan(), i.tipe()));
            hitung.dibuat();
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }
}
