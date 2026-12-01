package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Import Mata Kuliah: tabel {@code mata_kuliah}, kunci alami = idMatkul (harus baru; yang sudah ada dan identik dilewati).
 */
@Component
public class MataKuliahImportHandler implements ImportHandler {

    private static final int SKS_MAKS = 24;

    private record Isian(int baris, String idMatkul, String nama, short sks) {
    }

    private final MataKuliahRepository mataKuliahRepository;
    private final EntityManager em;

    public MataKuliahImportHandler(MataKuliahRepository mataKuliahRepository, EntityManager em) {
        this.mataKuliahRepository = mataKuliahRepository;
        this.em = em;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.MATA_KULIAH;
    }

    @Override
    public ImportResultDTO proses(List<ImportRow> baris) {
        ImportErrors errors = new ImportErrors();
        List<Isian> sah = new ArrayList<>();
        Map<String, Integer> barisPerKode = new HashMap<>();

        for (ImportRow r : baris) {
            String id = r.kode("idMatkul", 10, errors);
            String nama = r.teksWajib("nama", 100, errors);
            Integer sks = r.angka("sks", 1, SKS_MAKS, errors);

            if (id != null) {
                Integer sebelumnya = barisPerKode.putIfAbsent(id, r.nomorBaris());
                if (sebelumnya != null) {
                    errors.add(r.nomorBaris(), "idMatkul", "Kode mata kuliah '" + id
                        + "' duplikat dengan baris " + sebelumnya + " pada file yang sama.");
                    id = null;
                }
            }
            if (id != null && nama != null && sks != null) {
                sah.add(new Isian(r.nomorBaris(), id, nama, sks.shortValue()));
            }
        }

        Map<String, MataKuliah> ada = sah.isEmpty() ? Map.of() : mataKuliahRepository
            .findAllById(sah.stream().map(Isian::idMatkul).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(m -> m.getIdMatkul().trim(), m -> m));

        for (Isian i : sah) {
            MataKuliah lama = ada.get(i.idMatkul());
            if (lama != null && (!lama.getNama().equals(i.nama()) || lama.getSks() != i.sks())) {
                errors.add(i.baris(), "idMatkul", "Kode mata kuliah '" + i.idMatkul() + "' sudah terdaftar sebagai '"
                    + lama.getNama() + "' (" + lama.getSks() + " SKS) dengan data berbeda. " + SARAN_ID_BARU);
            }
        }
        errors.throwIfAny();

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            if (ada.containsKey(i.idMatkul())) {
                hitung.tidakBerubah();
            } else {
                em.persist(new MataKuliah(i.idMatkul(), i.nama(), i.sks()));
                hitung.dibuat();
            }
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }
}
