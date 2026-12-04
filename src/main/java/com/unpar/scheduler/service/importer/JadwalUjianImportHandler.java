package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class JadwalUjianImportHandler implements ImportHandler {

    private static final String[] KOLOM_PENGAWAS = {"pengawas1", "pengawas2", "pengawas3"};

    private record SlotPengawas(String kolom, String nidn) {
    }

    private record Isian(
        int baris,
        String semester,
        String idMatkul,
        String jenis,
        LocalDate tanggal,
        LocalTime jamMulai,
        LocalTime jamSelesai,
        String ruangan,
        List<SlotPengawas> pengawas
    ) {
        String kunciMkb() {
            return semester + "|" + idMatkul;
        }

        String kunciUjian() {
            return kunciMkb() + "|" + jenis + "|" + ruangan;
        }
    }

    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final UjianRepository ujianRepository;
    private final DosenRepository dosenRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final EntityManager em;

    public JadwalUjianImportHandler(
        MataKuliahBukaRepository mataKuliahBukaRepository,
        UjianRepository ujianRepository,
        DosenRepository dosenRepository,
        PengawasUjianRepository pengawasUjianRepository,
        EntityManager em
    ) {
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.ujianRepository = ujianRepository;
        this.dosenRepository = dosenRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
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
            String semester = r.semesterTerpisah("semesterAkademik", ImportRow.KOLOM_KODE_SEMESTER, errors);
            String idMatkul = r.kode("idMatkul", 10, errors);
            String jenis = r.pilihan("jenisUjian", List.of("UTS", "UAS"), errors);
            LocalDate tanggal = r.tanggal("tanggal", errors);
            LocalTime mulai = r.jam("jamMulai", errors);
            LocalTime selesai = r.jam("jamSelesai", errors);
            String ruangan = r.teksWajib("ruangan", 20, errors);

            List<SlotPengawas> pengawasSlot = new ArrayList<>(3);
            Set<String> unikPengawas = new LinkedHashSet<>();
            boolean pengawasDuplikat = false;
            for (String namaKolom : KOLOM_PENGAWAS) {
                String nid = r.identitasOpsional(namaKolom, errors);
                if (nid == null) {
                    continue;
                }
                if (!unikPengawas.add(nid)) {
                    errors.add(r.nomorBaris(), namaKolom,
                        "Dosen pengawas '" + nid + "' tidak boleh dipilih lebih dari satu kali pada ujian yang sama.");
                    pengawasDuplikat = true;
                } else {
                    pengawasSlot.add(new SlotPengawas(namaKolom, nid));
                }
            }

            if (mulai != null && selesai != null && !selesai.isAfter(mulai)) {
                errors.add(r.nomorBaris(), "jamSelesai", "Jam selesai (" + selesai + ") harus setelah jam mulai ("
                    + mulai + ").");
                continue;
            }
            if (semester == null || idMatkul == null || jenis == null || tanggal == null
                || mulai == null || selesai == null || ruangan == null || pengawasDuplikat) {
                continue;
            }

            Isian isian = new Isian(r.nomorBaris(), semester, idMatkul, jenis, tanggal, mulai, selesai, ruangan, pengawasSlot);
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

        Set<String> semuaNidPengawas = sah.stream()
            .flatMap(i -> i.pengawas().stream())
            .map(SlotPengawas::nidn)
            .collect(Collectors.toSet());
        Map<String, Dosen> dosenMap = semuaNidPengawas.isEmpty() ? Map.of() : dosenRepository.findAllById(semuaNidPengawas)
            .stream()
            .collect(Collectors.toMap(d -> d.getNomorIndukDosen().trim(), d -> d));

        for (Isian i : sah) {
            if (!mkb.containsKey(i.kunciMkb())) {
                errors.add(i.baris(), "idMatkul", "Mata kuliah " + i.idMatkul() + " belum dibuka pada semester "
                    + i.semester() + ". Import Mata Kuliah Buka & Kelas terlebih dahulu.");
            }
            for (SlotPengawas sp : i.pengawas()) {
                if (!dosenMap.containsKey(sp.nidn())) {
                    errors.add(i.baris(), sp.kolom(), "Dosen pengawas '" + sp.nidn()
                        + "' belum terdaftar. Import Data Dosen terlebih dahulu.");
                }
            }
        }
        errors.throwIfAny();

        Map<String, Ujian> ada = new HashMap<>();
        if (!mkb.isEmpty()) {
            Map<Integer, String> kunciPerId = new HashMap<>();
            mkb.forEach((kunci, m) -> kunciPerId.put(m.getIdMatkulBuka(), kunci));
            for (Ujian u : ujianRepository.findAllByIdMatkulBukaIn(kunciPerId.keySet())) {
                String kunciMkb = kunciPerId.get(u.getMataKuliahBuka().getIdMatkulBuka());
                ada.put(kunciMkb + "|" + u.getJenisUjian().trim() + "|" + u.getRuangan(), u);
            }
        }

        Map<Integer, List<PengawasUjian>> pengawasAdaPerUjian = new HashMap<>();
        boolean adaIsianPengawas = sah.stream().anyMatch(i -> !i.pengawas().isEmpty());
        if (!ada.isEmpty() && adaIsianPengawas) {
            Set<Integer> idUjianAda = ada.values().stream()
                .map(Ujian::getIdUjian)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            if (!idUjianAda.isEmpty()) {
                for (PengawasUjian pu : pengawasUjianRepository.findByUjianIdsWithDosen(idUjianAda)) {
                    pengawasAdaPerUjian
                        .computeIfAbsent(pu.getUjian().getIdUjian(), k -> new ArrayList<>())
                        .add(pu);
                }
            }
        }

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            Ujian lama = ada.get(i.kunciUjian());
            if (lama == null) {
                Ujian baru = new Ujian(null, mkb.get(i.kunciMkb()), i.jenis(), i.tanggal(),
                    i.jamMulai(), i.jamSelesai(), i.ruangan());
                em.persist(baru);
                for (SlotPengawas sp : i.pengawas()) {
                    em.persist(new PengawasUjian(baru, dosenMap.get(sp.nidn())));
                }
                hitung.dibuat();
                continue;
            }

            boolean jadwalBerubah = !lama.getTanggal().equals(i.tanggal())
                || !lama.getJamMulai().equals(i.jamMulai())
                || !lama.getJamSelesai().equals(i.jamSelesai());
            if (jadwalBerubah) {
                lama.setTanggal(i.tanggal());
                lama.setJamMulai(i.jamMulai());
                lama.setJamSelesai(i.jamSelesai());
            }

            boolean pengawasBerubah = false;
            if (!i.pengawas().isEmpty()) {
                Set<String> targetNid = i.pengawas().stream()
                    .map(SlotPengawas::nidn)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
                List<PengawasUjian> daftarLama = pengawasAdaPerUjian.getOrDefault(lama.getIdUjian(), List.of());
                Set<String> nidLama = daftarLama.stream()
                    .map(pu -> pu.getDosen().getNomorIndukDosen().trim())
                    .collect(Collectors.toSet());
                if (!nidLama.equals(targetNid)) {
                    for (PengawasUjian pu : daftarLama) {
                        if (!targetNid.contains(pu.getDosen().getNomorIndukDosen().trim())) {
                            em.remove(pu);
                        }
                    }
                    em.flush();
                    for (String nid : targetNid) {
                        if (!nidLama.contains(nid)) {
                            em.persist(new PengawasUjian(lama, dosenMap.get(nid)));
                        }
                    }
                    pengawasBerubah = true;
                }
            }

            if (jadwalBerubah || pengawasBerubah) {
                hitung.diperbarui();
            } else {
                hitung.tidakBerubah();
            }
        }
        em.flush();
        return hitung.hasil(jenis(), baris.size(), null);
    }
}
