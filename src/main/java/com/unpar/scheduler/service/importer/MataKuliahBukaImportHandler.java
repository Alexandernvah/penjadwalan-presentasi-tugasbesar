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
 * Import Mata Kuliah & Kelas (satu baris per kelas).
 * Kunci alami: mata kuliah buka = (idMatkul, semesterAkademik); kelas = (mata kuliah buka, kodeKelas).
 * Semester baru menghasilkan baris baru sehingga data semester sebelumnya tidak tertimpa (TC-AD.10).
 *
 * <p>Peran dosen: kolom {@code nomorIndukKoordinator} = koordinator mata kuliah buka (satu per mata kuliah buka),
 * kolom {@code nomorIndukPemegangKelas} (opsional) = penanggung jawab/pemegang kelas (satu per kelas).
 * Pemegang kelas yang kolomnya dikosongkan tidak diubah, sehingga import ulang tidak menghapus data
 * yang sudah diisi lewat import sebelumnya atau lewat tombol Edit.
 */
@Component
public class MataKuliahBukaImportHandler implements ImportHandler {

    private record Isian(
        int baris,
        String semester,
        String idMatkul,
        String namaMatkul,
        Integer sks,
        String nomorIndukKoordinator,
        String kodeKelas,
        String nomorIndukPemegangKelas
    ) {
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

    public MataKuliahBukaImportHandler(
        MataKuliahRepository mataKuliahRepository,
        DosenRepository dosenRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        KelasRepository kelasRepository,
        EntityManager em
    ) {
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
            String semester = r.semesterTerpisah("semesterAkademik", "semesterSaatIni", errors);
            String idMatkul = r.kode("idMatkul", 10, errors);
            String namaMatkul = r.teksOpsional("namaMatkul", 100, errors);
            Integer sks = r.angkaOpsional("sks", 1, 24, errors);
            String nidKoordinator = r.identitas("nomorIndukKoordinator", errors);
            String kodeKelas = r.kodeKelas("kodeKelas", errors);
            String nidPemegangKelas = r.identitasOpsional("nomorIndukPemegangKelas", errors);

            if (semester == null || idMatkul == null || nidKoordinator == null || kodeKelas == null) {
                continue;
            }
            Isian isian = new Isian(
                r.nomorBaris(), semester, idMatkul, namaMatkul, sks, nidKoordinator, kodeKelas, nidPemegangKelas);

            Integer sebelumnya = barisPerKelas.putIfAbsent(isian.kunciKelas(), r.nomorBaris());
            if (sebelumnya != null) {
                errors.add(r.nomorBaris(), "kodeKelas", "Kelas " + kodeKelas + " mata kuliah " + idMatkul
                    + " semester " + semester + " duplikat dengan baris " + sebelumnya + " pada file yang sama.");
                continue;
            }

            Isian pertama = pertamaPerMkb.putIfAbsent(isian.kunciMkb(), isian);
            if (pertama != null && !pertama.nomorIndukKoordinator().equals(nidKoordinator)) {
                errors.add(r.nomorBaris(), "nomorIndukKoordinator", "Koordinator berbeda dengan baris "
                    + pertama.baris() + " untuk mata kuliah " + idMatkul + " semester " + semester
                    + " (satu mata kuliah buka hanya memiliki satu dosen koordinator).");
                continue;
            }
            sah.add(isian);
        }

        Map<String, MataKuliah> matkul = new HashMap<>();
        if (!sah.isEmpty()) {
            mataKuliahRepository
                .findAllById(sah.stream().map(Isian::idMatkul).collect(Collectors.toSet()))
                .forEach(m -> matkul.put(m.getIdMatkul().trim(), m));
        }

        Set<String> idDosen = new HashSet<>();
        for (Isian i : sah) {
            idDosen.add(i.nomorIndukKoordinator());
            if (i.nomorIndukPemegangKelas() != null) {
                idDosen.add(i.nomorIndukPemegangKelas());
            }
        }
        Map<String, Dosen> dosen = idDosen.isEmpty() ? Map.of() : dosenRepository.findAllById(idDosen)
            .stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), d -> d));

        Set<String> baruDidefinisikan = new HashSet<>();
        for (Isian i : sah) {
            if (!matkul.containsKey(i.idMatkul()) && !baruDidefinisikan.contains(i.idMatkul())) {
                if (i.namaMatkul() == null) {
                    errors.add(i.baris(), "namaMatkul", "Mata kuliah '" + i.idMatkul()
                        + "' belum terdaftar. Kolom namaMatkul wajib diisi.");
                }
                if (i.sks() == null) {
                    errors.add(i.baris(), "sks", "Mata kuliah '" + i.idMatkul()
                        + "' belum terdaftar. Kolom sks wajib diisi.");
                }
                if (i.namaMatkul() != null && i.sks() != null) {
                    baruDidefinisikan.add(i.idMatkul());
                }
            }
            if (!dosen.containsKey(i.nomorIndukKoordinator())) {
                errors.add(i.baris(), "nomorIndukKoordinator", "Dosen koordinator '" + i.nomorIndukKoordinator()
                    + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
            if (i.nomorIndukPemegangKelas() != null && !dosen.containsKey(i.nomorIndukPemegangKelas())) {
                errors.add(i.baris(), "nomorIndukPemegangKelas", "Dosen pemegang kelas '"
                    + i.nomorIndukPemegangKelas() + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
        }
        errors.throwIfAny();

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

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            boolean berubah = false;

            MataKuliah mkObj = matkul.get(i.idMatkul());
            if (mkObj == null) {
                mkObj = new MataKuliah(i.idMatkul(), i.namaMatkul(), i.sks().shortValue());
                em.persist(mkObj);
                matkul.put(i.idMatkul(), mkObj);
            } else {
                if (i.namaMatkul() != null && !i.namaMatkul().equals(mkObj.getNama())) {
                    mkObj.setNama(i.namaMatkul());
                    berubah = true;
                }
                if (i.sks() != null && !Objects.equals(mkObj.getSks(), i.sks().shortValue())) {
                    mkObj.setSks(i.sks().shortValue());
                    berubah = true;
                }
            }

            MataKuliahBuka mkb = mkbAda.get(i.kunciMkb());
            Dosen dosenObj = dosen.get(i.nomorIndukKoordinator());
            if (mkb == null) {
                mkb = new MataKuliahBuka(null, mkObj, i.semester(), dosenObj);
                em.persist(mkb);
                mkbAda.put(i.kunciMkb(), mkb);
            } else if (!mkb.getKoordinator().getNomorIndukDosen().trim().equals(i.nomorIndukKoordinator())) {
                mkb.setKoordinator(dosenObj);
                berubah = true;
            }

            Dosen pemegangKelas = i.nomorIndukPemegangKelas() == null
                ? null
                : dosen.get(i.nomorIndukPemegangKelas());

            Kelas kelas = kelasAda.get(i.kunciKelas());
            if (kelas == null) {
                kelas = new Kelas(null, mkb, i.kodeKelas(), pemegangKelas);
                em.persist(kelas);
                kelasAda.put(i.kunciKelas(), kelas);
                hitung.dibuat();
                continue;
            }

            // Kolom pemegang kelas kosong = pertahankan nilai yang sudah ada.
            if (pemegangKelas != null && !samaDosen(kelas.getPenanggungJawab(), i.nomorIndukPemegangKelas())) {
                kelas.setPenanggungJawab(pemegangKelas);
                berubah = true;
            }
            if (berubah) {
                hitung.diperbarui();
            } else {
                hitung.tidakBerubah();
            }
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }

    private static boolean samaDosen(Dosen dosen, String nomorInduk) {
        return dosen != null && dosen.getNomorIndukDosen().trim().equals(nomorInduk);
    }
}
