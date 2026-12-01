package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Import Mata Kuliah Buka & Kelas (satu baris per kelas).
 * Kunci alami: mata kuliah buka = (idMatkul, semesterAkademik); kelas = (mata kuliah buka, kodeKelas).
 * Semester baru menghasilkan baris baru sehingga data semester sebelumnya tidak tertimpa (TC-AD.10).
 * <p>
 * Aturan: satu mata kuliah hanya dibuka SATU kali per semester (satu {@code idMatkulBuka}; dijaga juga oleh
 * UNIQUE (id_matkul, semester_akademik) di basis data), tetapi satu pembukaan boleh memiliki banyak kelas.
 * Baris untuk pembukaan yang sudah ada hanya boleh menambah kelas baru dengan koordinator yang sama;
 * kelas yang sudah ada dan identik dilewati; yang berbeda ditolak (ID harus baru).
 */
@Component
public class MataKuliahBukaImportHandler implements ImportHandler {

    private record Isian(int baris, String semester, String idMatkul, String koordinator,
                         String kodeKelas, String penanggungJawab) {
        String kunciMkb() {
            return semester + "|" + idMatkul;
        }

        String kunciKelas() {
            return semester + "|" + idMatkul + "|" + kodeKelas;
        }
    }

    private final MataKuliahRepository mataKuliahRepository;
    private final DosenRepository dosenRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final KelasRepository kelasRepository;
    private final EntityManager em;

    public MataKuliahBukaImportHandler(MataKuliahRepository mataKuliahRepository,
                                       DosenRepository dosenRepository,
                                       MataKuliahBukaRepository mataKuliahBukaRepository,
                                       KelasRepository kelasRepository,
                                       EntityManager em) {
        this.mataKuliahRepository = mataKuliahRepository;
        this.dosenRepository = dosenRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.kelasRepository = kelasRepository;
        this.em = em;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.MATA_KULIAH_BUKA;
    }

    @Override
    public ImportResultDTO proses(List<ImportRow> baris) {
        ImportErrors errors = new ImportErrors();
        List<Isian> sah = new ArrayList<>();
        Map<String, Integer> barisPerKelas = new HashMap<>();
        Map<String, Isian> pertamaPerMkb = new HashMap<>();

        for (ImportRow r : baris) {
            String semester = r.semester("semesterAkademik", errors);
            String idMatkul = r.kode("idMatkul", 10, errors);
            String koordinator = r.identitas("nomorIndukKoordinator", errors);
            String kodeKelas = r.kodeKelas("kodeKelas", errors);
            String pj = r.identitasOpsional("nomorIndukPenanggungJawab", errors);

            if (semester == null || idMatkul == null || koordinator == null || kodeKelas == null) {
                continue;
            }
            Isian isian = new Isian(r.nomorBaris(), semester, idMatkul, koordinator, kodeKelas, pj);

            Integer sebelumnya = barisPerKelas.putIfAbsent(isian.kunciKelas(), r.nomorBaris());
            if (sebelumnya != null) {
                errors.add(r.nomorBaris(), "kodeKelas", "Kelas " + kodeKelas + " mata kuliah " + idMatkul
                    + " semester " + semester + " duplikat dengan baris " + sebelumnya + " pada file yang sama.");
                continue;
            }

            Isian pertama = pertamaPerMkb.putIfAbsent(isian.kunciMkb(), isian);
            if (pertama != null && !pertama.koordinator().equals(koordinator)) {
                errors.add(r.nomorBaris(), "nomorIndukKoordinator", "Koordinator berbeda dengan baris "
                    + pertama.baris() + " untuk mata kuliah " + idMatkul + " semester " + semester
                    + " (satu mata kuliah buka hanya memiliki satu koordinator).");
                continue;
            }
            sah.add(isian);
        }

        // Keterkaitan dengan data master yang sudah ada.
        Map<String, MataKuliah> matkul = mataKuliahRepository
            .findAllById(sah.stream().map(Isian::idMatkul).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(m -> m.getIdMatkul().trim(), m -> m));

        Set<String> idDosen = new HashSet<>();
        for (Isian i : sah) {
            idDosen.add(i.koordinator());
            if (i.penanggungJawab() != null) {
                idDosen.add(i.penanggungJawab());
            }
        }
        Map<String, Dosen> dosen = idDosen.isEmpty() ? Map.of() : dosenRepository.findAllById(idDosen)
            .stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), d -> d));

        for (Isian i : sah) {
            if (!matkul.containsKey(i.idMatkul())) {
                errors.add(i.baris(), "idMatkul", "Mata kuliah '" + i.idMatkul()
                    + "' belum terdaftar. Import data Mata Kuliah terlebih dahulu.");
            }
            if (!dosen.containsKey(i.koordinator())) {
                errors.add(i.baris(), "nomorIndukKoordinator", "Dosen koordinator '" + i.koordinator()
                    + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
            if (i.penanggungJawab() != null && !dosen.containsKey(i.penanggungJawab())) {
                errors.add(i.baris(), "nomorIndukPenanggungJawab", "Dosen penanggung jawab '"
                    + i.penanggungJawab() + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
        }

        // Pembukaan & kelas yang sudah ada pada semester terkait.
        Set<String> semester = sah.stream().map(Isian::semester).collect(Collectors.toSet());
        Map<String, MataKuliahBuka> mkbAda = new HashMap<>();
        Map<String, Kelas> kelasAda = new HashMap<>();
        if (!semester.isEmpty()) {
            for (MataKuliahBuka m : mataKuliahBukaRepository.findAllBySemesterIn(semester)) {
                mkbAda.put(m.getSemesterAkademik().trim() + "|" + m.getMatakuliah().getIdMatkul().trim(), m);
            }
            for (Kelas k : kelasRepository.findAllWithMatkulBySemesterIn(semester)) {
                MataKuliahBuka m = k.getMataKuliahBuka();
                kelasAda.put(m.getSemesterAkademik().trim() + "|" + m.getMatakuliah().getIdMatkul().trim()
                    + "|" + k.getKodeKelas().trim(), k);
            }
        }

        // Satu mata kuliah hanya dibuka satu kali per semester; kelas yang sudah ada tidak boleh berubah.
        for (Isian i : sah) {
            MataKuliahBuka mkb = mkbAda.get(i.kunciMkb());
            if (mkb != null) {
                String koordinatorLama = mkb.getKoordinator().getNomorIndukDosen().trim();
                if (!koordinatorLama.equals(i.koordinator())) {
                    errors.add(i.baris(), "nomorIndukKoordinator", "Mata kuliah " + i.idMatkul()
                        + " sudah dibuka pada semester " + i.semester() + " dengan koordinator " + koordinatorLama
                        + ". Satu mata kuliah hanya dibuka satu kali per semester (boleh banyak kelas, tetapi "
                        + "koordinatornya satu). " + SARAN_ID_BARU);
                    continue;
                }
            }
            Kelas kelas = kelasAda.get(i.kunciKelas());
            if (kelas != null) {
                String pjLama = kelas.getPenanggungJawab() == null
                    ? null : kelas.getPenanggungJawab().getNomorIndukDosen().trim();
                if (!Objects.equals(pjLama, i.penanggungJawab())) {
                    errors.add(i.baris(), "kodeKelas", "Kelas " + i.kodeKelas() + " mata kuliah " + i.idMatkul()
                        + " semester " + i.semester() + " sudah terdaftar dengan penanggung jawab "
                        + (pjLama == null ? "(kosong)" : pjLama) + " (data berbeda). " + SARAN_ID_BARU);
                }
            }
        }
        errors.throwIfAny();

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            if (kelasAda.containsKey(i.kunciKelas())) {
                hitung.tidakBerubah();   // kelas sudah ada dengan data identik
                continue;
            }

            MataKuliahBuka mkb = mkbAda.get(i.kunciMkb());
            if (mkb == null) {
                mkb = new MataKuliahBuka(null, matkul.get(i.idMatkul()), i.semester(), dosen.get(i.koordinator()));
                em.persist(mkb);
                mkbAda.put(i.kunciMkb(), mkb);
            }
            Dosen pj = i.penanggungJawab() == null ? null : dosen.get(i.penanggungJawab());
            Kelas kelas = new Kelas(null, mkb, i.kodeKelas(), pj);
            em.persist(kelas);
            kelasAda.put(i.kunciKelas(), kelas);
            hitung.dibuat();
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }
}
