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
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class MataKuliahBukaImportHandler implements ImportHandler {

    private record Isian(
        int baris,
        String semester,
        String idMatkul,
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
        List<Isian> daftarIsian = bacaIsian(baris, errors);

        Map<String, MataKuliah> matkul = muatMataKuliah(daftarIsian);
        Map<String, Dosen> dosen = muatDosen(daftarIsian);
        validasiReferensi(daftarIsian, matkul, dosen, errors);
        errors.throwIfAny();

        ImportCounter hitung = new ImportCounter();
        simpan(daftarIsian, matkul, dosen, hitung);
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }

    private List<Isian> bacaIsian(List<ImportRow> daftarBaris, ImportErrors errors) {
        List<Isian> daftarSah = new ArrayList<>();
        Map<String, Integer> barisPerKelas = new HashMap<>();
        Map<String, Isian> pertamaPerMkb = new HashMap<>();

        for (ImportRow barisImport : daftarBaris) {
            Isian isian = bacaSatuBaris(barisImport, errors);
            if (isian != null && lolosValidasiDuplikatFile(isian, barisPerKelas, pertamaPerMkb, errors)) {
                daftarSah.add(isian);
            }
        }
        return daftarSah;
    }

    private Isian bacaSatuBaris(ImportRow barisImport, ImportErrors errors) {
        String semester = barisImport.semesterTerpisah("semesterAkademik", ImportRow.KOLOM_KODE_SEMESTER, errors);
        String idMatkul = barisImport.kode("idMatkul", 10, errors);
        String nidKoordinator = barisImport.identitas("nomorIndukKoordinator", errors);
        String kodeKelas = barisImport.kodeKelas("kodeKelas", errors);
        String nidPemegangKelas = barisImport.identitasOpsional("nomorIndukPemegangKelas", errors);

        if (semester == null || idMatkul == null || nidKoordinator == null || kodeKelas == null) {
            return null;
        }
        return new Isian(barisImport.nomorBaris(), semester, idMatkul, nidKoordinator, kodeKelas, nidPemegangKelas);
    }

    private boolean lolosValidasiDuplikatFile(
        Isian isian,
        Map<String, Integer> barisPerKelas,
        Map<String, Isian> pertamaPerMkb,
        ImportErrors errors
    ) {
        Integer barisSebelumnya = barisPerKelas.putIfAbsent(isian.kunciKelas(), isian.baris());
        if (barisSebelumnya != null) {
            errors.add(isian.baris(), "kodeKelas", "Kelas " + isian.kodeKelas() + " mata kuliah " + isian.idMatkul()
                + " semester " + isian.semester() + " duplikat dengan baris " + barisSebelumnya + " pada file yang sama.");
            return false;
        }

        Isian pertama = pertamaPerMkb.putIfAbsent(isian.kunciMkb(), isian);
        if (pertama != null && !pertama.nomorIndukKoordinator().equals(isian.nomorIndukKoordinator())) {
            errors.add(isian.baris(), "nomorIndukKoordinator", "Koordinator berbeda dengan baris "
                + pertama.baris() + " untuk mata kuliah " + isian.idMatkul() + " semester " + isian.semester()
                + " (satu mata kuliah buka hanya memiliki satu dosen koordinator).");
            return false;
        }
        return true;
    }

    private Map<String, MataKuliah> muatMataKuliah(List<Isian> daftarIsian) {
        Map<String, MataKuliah> matkul = new HashMap<>();
        if (daftarIsian.isEmpty()) {
            return matkul;
        }
        Set<String> idMatkul = daftarIsian.stream().map(Isian::idMatkul).collect(Collectors.toSet());
        for (MataKuliah mataKuliah : mataKuliahRepository.findAllById(idMatkul)) {
            matkul.put(mataKuliah.getIdMatkul().trim(), mataKuliah);
        }
        return matkul;
    }

    private Map<String, Dosen> muatDosen(List<Isian> daftarIsian) {
        Set<String> nomorInduk = new HashSet<>();
        for (Isian isian : daftarIsian) {
            nomorInduk.add(isian.nomorIndukKoordinator());
            if (isian.nomorIndukPemegangKelas() != null) {
                nomorInduk.add(isian.nomorIndukPemegangKelas());
            }
        }
        if (nomorInduk.isEmpty()) {
            return Map.of();
        }
        return dosenRepository.findAllById(nomorInduk)
            .stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), Function.identity()));
    }

    private void validasiReferensi(
        List<Isian> daftarIsian,
        Map<String, MataKuliah> matkul,
        Map<String, Dosen> dosen,
        ImportErrors errors
    ) {
        for (Isian isian : daftarIsian) {
            if (!matkul.containsKey(isian.idMatkul())) {
                errors.add(isian.baris(), "idMatkul", "Mata kuliah '" + isian.idMatkul()
                    + "' belum terdaftar pada data master. Tambahkan lebih dulu lewat tab Mata Kuliah (Tambah Manual).");
            }
            if (!dosen.containsKey(isian.nomorIndukKoordinator())) {
                errors.add(isian.baris(), "nomorIndukKoordinator", "Dosen koordinator '"
                    + isian.nomorIndukKoordinator() + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
            if (isian.nomorIndukPemegangKelas() != null && !dosen.containsKey(isian.nomorIndukPemegangKelas())) {
                errors.add(isian.baris(), "nomorIndukPemegangKelas", "Dosen pemegang kelas '"
                    + isian.nomorIndukPemegangKelas() + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
            }
        }
    }

    private void simpan(
        List<Isian> daftarIsian,
        Map<String, MataKuliah> matkul,
        Map<String, Dosen> dosen,
        ImportCounter hitung
    ) {
        Set<String> semester = daftarIsian.stream().map(Isian::semester).collect(Collectors.toSet());
        Map<String, MataKuliahBuka> mkbAda = new HashMap<>();
        Map<String, Kelas> kelasAda = new HashMap<>();
        muatDataSemester(semester, mkbAda, kelasAda);

        for (Isian isian : daftarIsian) {
            simpanSatuIsian(isian, matkul, dosen, mkbAda, kelasAda, hitung);
        }
    }

    private void simpanSatuIsian(
        Isian isian,
        Map<String, MataKuliah> matkul,
        Map<String, Dosen> dosen,
        Map<String, MataKuliahBuka> mkbAda,
        Map<String, Kelas> kelasAda,
        ImportCounter hitung
    ) {
        Dosen dosenKoordinator = dosen.get(isian.nomorIndukKoordinator());
        boolean berubah = false;

        MataKuliahBuka mkb = mkbAda.get(isian.kunciMkb());
        if (mkb == null) {
            mkb = new MataKuliahBuka(null, matkul.get(isian.idMatkul()), isian.semester(), dosenKoordinator);
            em.persist(mkb);
            mkbAda.put(isian.kunciMkb(), mkb);
        } else if (!mkb.getKoordinator().getNomorIndukDosen().trim().equals(isian.nomorIndukKoordinator())) {
            mkb.setKoordinator(dosenKoordinator);
            berubah = true;
        }

        Dosen pemegangKelas = cariPemegangKelas(isian, dosen);
        Kelas kelas = kelasAda.get(isian.kunciKelas());
        if (kelas == null) {
            kelasAda.put(isian.kunciKelas(), buatKelas(mkb, isian, pemegangKelas, dosenKoordinator));
            hitung.dibuat();
            return;
        }

        if (perbaruiPemegangKelas(kelas, isian, pemegangKelas, dosenKoordinator)) {
            berubah = true;
        }
        if (berubah) {
            hitung.diperbarui();
        } else {
            hitung.tidakBerubah();
        }
    }

    private void muatDataSemester(
        Set<String> semester,
        Map<String, MataKuliahBuka> mkbAda,
        Map<String, Kelas> kelasAda
    ) {
        if (semester.isEmpty()) {
            return;
        }
        for (MataKuliahBuka mataKuliahBuka : mataKuliahBukaRepository.findAllBySemesterIn(semester)) {
            mkbAda.put(
                mataKuliahBuka.getSemesterAkademik().trim() + "|" + mataKuliahBuka.getMatakuliah().getIdMatkul().trim(),
                mataKuliahBuka
            );
        }
        for (Kelas kelas : kelasRepository.findAllWithMatkulBySemesterIn(semester)) {
            MataKuliahBuka mataKuliahBuka = kelas.getMataKuliahBuka();
            kelasAda.put(
                mataKuliahBuka.getSemesterAkademik().trim() + "|" + mataKuliahBuka.getMatakuliah().getIdMatkul().trim()
                    + "|" + kelas.getKodeKelas().trim(),
                kelas
            );
        }
    }

    private Dosen cariPemegangKelas(Isian isian, Map<String, Dosen> dosen) {
        if (isian.nomorIndukPemegangKelas() == null) {
            return null;
        }
        return dosen.get(isian.nomorIndukPemegangKelas());
    }

    private Kelas buatKelas(MataKuliahBuka mkb, Isian isian, Dosen pemegangKelas, Dosen koordinator) {
        Dosen penanggungJawab = koordinator;
        if (pemegangKelas != null) {
            penanggungJawab = pemegangKelas;
        }
        Kelas kelas = new Kelas(null, mkb, isian.kodeKelas(), penanggungJawab);
        em.persist(kelas);
        return kelas;
    }

    private boolean perbaruiPemegangKelas(Kelas kelas, Isian isian, Dosen pemegangKelas, Dosen koordinator) {
        if (pemegangKelas == null) {
            if (kelas.getPenanggungJawab() != null) {
                return false;
            }
            kelas.setPenanggungJawab(koordinator);
            return true;
        }
        if (samaDosen(kelas.getPenanggungJawab(), isian.nomorIndukPemegangKelas())) {
            return false;
        }
        kelas.setPenanggungJawab(pemegangKelas);
        return true;
    }

    private static boolean samaDosen(Dosen dosen, String nomorInduk) {
        return dosen != null && dosen.getNomorIndukDosen().trim().equals(nomorInduk);
    }
}
