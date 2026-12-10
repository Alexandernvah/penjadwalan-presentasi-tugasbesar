package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
import com.unpar.scheduler.dto.kelompok.AnggotaItemDTO;
import com.unpar.scheduler.dto.kelompok.BatchCreateKelompokRequestDTO;
import com.unpar.scheduler.dto.kelompok.CreateKelompokRequestDTO;
import com.unpar.scheduler.dto.kelompok.KelasOptionKelompokDTO;
import com.unpar.scheduler.dto.kelompok.KelompokDetailDTO;
import com.unpar.scheduler.dto.kelompok.KelompokPageResponseDTO;
import com.unpar.scheduler.dto.kelompok.UpdateKelompokRequestDTO;
import com.unpar.scheduler.model.entity.AnggotaKelompok;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kelompok;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KelompokRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PresentasiRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional
public class KelompokService {

    private final KelompokRepository kelompokRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final KelasRepository kelasRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final PresentasiRepository presentasiRepository;

    public KelompokService(
        KelompokRepository kelompokRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        KelasRepository kelasRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        PresentasiRepository presentasiRepository
    ) {
        this.kelompokRepository = kelompokRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.kelasRepository = kelasRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.presentasiRepository = presentasiRepository;
    }

    @Transactional(readOnly = true)
    public KelompokPageResponseDTO getKelompokPage(String nidn, String requestedSemester, Integer requestedKelasId) {
        String targetNidn = normalizeNidn(nidn);
        List<SemesterOptionDTO> semesterOptions = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        String latestSemester;
        if (!semesterOptions.isEmpty()) {
            latestSemester = semesterOptions.get(0).kode();
        } else {
            latestSemester = resolveLatestSemesterOverall().orElse(null);
        }

        String selectedSemester;
        if (requestedSemester != null && !requestedSemester.isBlank()) {
            selectedSemester = requestedSemester.trim();
        } else {
            selectedSemester = latestSemester;
        }

        boolean isSemesterTerbaru;
        if (latestSemester == null) {
            isSemesterTerbaru = true;
        } else {
            isSemesterTerbaru = latestSemester.equals(selectedSemester);
        }

        if (selectedSemester == null || selectedSemester.isBlank()) {
            return new KelompokPageResponseDTO(
                semesterOptions,
                null,
                true,
                Collections.emptyList(),
                null,
                Collections.emptyList()
            );
        }

        List<KelasOptionKelompokDTO> kelasList = mapKelasOptions(
            kelasRepository.findKelasDosenPadaSemester(targetNidn, selectedSemester)
        );
        Integer selectedKelasId = resolveSelectedKelasId(kelasList, requestedKelasId);
        List<KelompokDetailDTO> kelompokList = selectedKelasId != null
            ? getKelompokByKelas(selectedKelasId)
            : Collections.emptyList();

        return new KelompokPageResponseDTO(
            semesterOptions,
            selectedSemester,
            isSemesterTerbaru,
            kelasList,
            selectedKelasId,
            kelompokList
        );
    }

    @Transactional(readOnly = true)
    public List<KelompokDetailDTO> getKelompokByKelas(Integer idKelas) {
        if (idKelas == null) {
            return Collections.emptyList();
        }

        List<Kelompok> kelompokList = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(idKelas);
        if (kelompokList.isEmpty()) {
            return Collections.emptyList();
        }

        List<KelompokDetailDTO> result = new ArrayList<>();
        for (Kelompok k : kelompokList) {
            List<AnggotaItemDTO> anggotaDTOs = mapAnggota(anggotaKelompokRepository.findByKelompok_IdKelompok(k.getIdKelompok()));
            result.add(toKelompokDetailDTO(k, anggotaDTOs));
        }

        return result;
    }

    public KelompokDetailDTO createKelompok(CreateKelompokRequestDTO request) {
        if (request == null || request.idKelas() == null) {
            throw new IllegalArgumentException("Data kelas dan kelompok tidak valid");
        }
        int durasi = validateDurasiMenit(request.durasiMenit());

        Kelas kelas = kelasRepository.findById(request.idKelas())
            .orElseThrow(() -> new IllegalArgumentException("Kelas dengan ID " + request.idKelas() + " tidak ditemukan"));
        ensureSemesterTerbaru(kelas);

        Kelompok kelompok = new Kelompok();
        kelompok.setKelas(kelas);
        kelompok.setNoKelompok(request.nomorKelompok() != null ? request.nomorKelompok().shortValue() : (short) 1);
        kelompok.setKapasitas(request.batasKapasitas() != null ? request.batasKapasitas().shortValue() : (short) 4);
        kelompok.setDurasiPresentasi((short) durasi);
        kelompok.setTopik(request.topik());

        Kelompok saved = kelompokRepository.save(kelompok);
        return toKelompokDetailDTO(saved, new ArrayList<>());
    }

    public List<KelompokDetailDTO> batchCreateKelompok(BatchCreateKelompokRequestDTO request) {
        if (request == null || request.idKelas() == null) {
            throw new IllegalArgumentException("Data kelas tidak valid");
        }

        int jumlah = (request.jumlahKelompok() != null && request.jumlahKelompok() > 0) ? request.jumlahKelompok() : 1;
        int kapasitas = (request.batasKapasitas() != null && request.batasKapasitas() > 0) ? request.batasKapasitas() : 5;
        int durasi = validateDurasiMenit(request.durasiMenit());

        Kelas kelas = kelasRepository.findById(request.idKelas())
            .orElseThrow(() -> new IllegalArgumentException("Kelas dengan ID " + request.idKelas() + " tidak ditemukan"));
        ensureSemesterTerbaru(kelas);

        List<Kelompok> existingKelompok = kelompokRepository.findByKelas_IdKelasOrderByNoKelompokAsc(request.idKelas());
        int currentMax = existingKelompok.stream()
            .mapToInt(k -> k.getNoKelompok() != null ? k.getNoKelompok().intValue() : 0)
            .max()
            .orElse(0);

        List<Kelompok> newEntities = new ArrayList<>();
        boolean hasCustomTopik = (request.defaultTopik() != null && !request.defaultTopik().isBlank());
        String customTopik = hasCustomTopik ? request.defaultTopik().trim() : null;

        for (int i = 1; i <= jumlah; i++) {
            int nomorBaru = currentMax + i;
            String topik = hasCustomTopik ? customTopik : ("Kelompok " + nomorBaru);

            Kelompok kelompok = new Kelompok();
            kelompok.setKelas(kelas);
            kelompok.setNoKelompok((short) nomorBaru);
            kelompok.setKapasitas((short) kapasitas);
            kelompok.setDurasiPresentasi((short) durasi);
            kelompok.setTopik(topik);
            newEntities.add(kelompok);
        }

        kelompokRepository.saveAll(newEntities);

        return getKelompokByKelas(request.idKelas());
    }

    public KelompokDetailDTO updateKelompok(Integer idKelompok, UpdateKelompokRequestDTO request) {
        if (idKelompok == null) {
            throw new IllegalArgumentException("ID kelompok tidak valid");
        }

        Kelompok kelompok = kelompokRepository.findById(idKelompok)
            .orElseThrow(() -> new IllegalArgumentException("Kelompok dengan ID " + idKelompok + " tidak ditemukan"));
        ensureSemesterTerbaru(kelompok.getKelas());

        if (request != null) {
            if (request.topik() != null && !request.topik().isBlank()) {
                kelompok.setTopik(request.topik().trim());
            }
            if (request.batasKapasitas() != null && request.batasKapasitas() > 0) {
                kelompok.setKapasitas(request.batasKapasitas().shortValue());
            }
            if (request.durasiMenit() != null) {
                kelompok.setDurasiPresentasi((short) validateDurasiMenit(request.durasiMenit()));
            }
        }
        if (kelompok.getDurasiPresentasi() == null || kelompok.getDurasiPresentasi() < 5) {
            throw new IllegalArgumentException("Durasi presentasi minimal 5 menit");
        }

        Kelompok saved = kelompokRepository.save(kelompok);
        List<AnggotaItemDTO> anggotaDTOs = mapAnggota(anggotaKelompokRepository.findByKelompok_IdKelompok(saved.getIdKelompok()));
        return toKelompokDetailDTO(saved, anggotaDTOs);
    }

    private int validateDurasiMenit(Integer durasiMenit) {
        if (durasiMenit == null || durasiMenit < 5) {
            throw new IllegalArgumentException("Durasi presentasi minimal 5 menit");
        }
        return durasiMenit;
    }

    private List<AnggotaItemDTO> mapAnggota(List<AnggotaKelompok> anggotaList) {
        List<AnggotaItemDTO> anggotaDTOs = new ArrayList<>();
        for (AnggotaKelompok ak : anggotaList) {
            if (ak.getMahasiswa() != null) {
                anggotaDTOs.add(new AnggotaItemDTO(
                    ak.getMahasiswa().getNpm(),
                    ak.getMahasiswa().getNama()
                ));
            }
        }
        return anggotaDTOs;
    }

    private KelompokDetailDTO toKelompokDetailDTO(Kelompok k, List<AnggotaItemDTO> anggotaDTOs) {
        int currentCount = anggotaDTOs.size();
        int maxCap = k.getKapasitas() != null ? k.getKapasitas().intValue() : 0;
        String status = (currentCount >= maxCap && maxCap > 0) ? "Lengkap" : "Menunggu Mahasiswa";
        Integer durasi = k.getDurasiPresentasi() != null ? k.getDurasiPresentasi().intValue() : null;

        return new KelompokDetailDTO(
            k.getIdKelompok(),
            k.getNoKelompok() != null ? k.getNoKelompok().intValue() : 1,
            k.getTopik() != null ? k.getTopik() : "-",
            maxCap,
            durasi,
            status,
            anggotaDTOs
        );
    }

    @Transactional
    public void deleteKelompok(Integer idKelompok) {
        if (idKelompok == null) {
            throw new IllegalArgumentException("ID kelompok tidak valid");
        }

        Kelompok target = kelompokRepository.findById(idKelompok)
                .orElseThrow(() -> new IllegalArgumentException("Kelompok tidak ditemukan dengan ID: " + idKelompok));
        ensureSemesterTerbaru(target.getKelas());

        presentasiRepository.deleteByKelompokId(idKelompok);

        anggotaKelompokRepository.deleteByKelompok_IdKelompok(idKelompok);

        kelompokRepository.delete(target);
    }

    private void ensureSemesterTerbaru(Kelas kelas) {
        if (kelas == null || kelas.getMataKuliahBuka() == null || kelas.getMataKuliahBuka().getSemesterAkademik() == null) {
            return;
        }
        String semesterKelas = kelas.getMataKuliahBuka().getSemesterAkademik().trim();
        if (semesterKelas.isEmpty()) {
            return;
        }
        Optional<String> latest = resolveLatestSemesterOverall();
        if (latest.isPresent() && !latest.get().equals(semesterKelas)) {
            throw DosenException.badRequest(
                "Semester lampau bersifat hanya-baca. Pengelolaan kelompok hanya dapat dilakukan pada semester terbaru."
            );
        }
    }

    private Optional<String> resolveLatestSemesterOverall() {
        List<SemesterOptionDTO> options = SemesterAkademikResolver.toSemesterOptions(
            mataKuliahBukaRepository.findDistinctSemester()
        );
        if (!options.isEmpty()) {
            return Optional.of(options.get(0).kode());
        }
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(code -> !code.isEmpty());
    }

    private List<KelasOptionKelompokDTO> mapKelasOptions(List<Kelas> kelasList) {
        if (kelasList == null || kelasList.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Integer, KelasOptionKelompokDTO> unique = new LinkedHashMap<>();
        for (Kelas k : kelasList) {
            if (k == null || k.getIdKelas() == null || unique.containsKey(k.getIdKelas())) {
                continue;
            }
            MataKuliah mk = k.getMataKuliahBuka() != null ? k.getMataKuliahBuka().getMatakuliah() : null;
            unique.put(k.getIdKelas(), new KelasOptionKelompokDTO(
                k.getIdKelas(),
                mk != null && mk.getIdMatkul() != null ? mk.getIdMatkul().trim() : "-",
                mk != null && mk.getNama() != null ? mk.getNama() : "-",
                k.getKodeKelas() != null ? k.getKodeKelas().trim() : "-"
            ));
        }
        return new ArrayList<>(unique.values());
    }

    private Integer resolveSelectedKelasId(List<KelasOptionKelompokDTO> kelasList, Integer requestedKelasId) {
        if (kelasList.isEmpty()) {
            return null;
        }
        if (requestedKelasId != null) {
            for (KelasOptionKelompokDTO option : kelasList) {
                if (requestedKelasId.equals(option.idKelas())) {
                    return requestedKelasId;
                }
            }
        }
        return kelasList.get(0).idKelas();
    }

    private static String normalizeNidn(String nidn) {
        if (nidn == null || nidn.isBlank()) {
            throw DosenException.badRequest("Identitas dosen tidak ditemukan. Silakan login ulang.");
        }
        return nidn.trim();
    }
}
