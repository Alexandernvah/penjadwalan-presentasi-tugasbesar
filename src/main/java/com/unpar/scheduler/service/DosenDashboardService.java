package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.dashboard.DosenDashboardSummaryDTO;
import com.unpar.scheduler.dto.dashboard.MataKuliahAjarItemDTO;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ringkasan dashboard dosen. Semua data berasal dari database: dosen yang tidak ditemukan menghasilkan galat,
 * dan dosen tanpa kelas pada semester aktif menerima daftar kosong (bukan data contoh).
 */
@Service
@Transactional(readOnly = true)
public class DosenDashboardService {

    private final DosenRepository dosenRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;

    public DosenDashboardService(
        DosenRepository dosenRepository,
        KelasRepository kelasRepository,
        KuliahRepository kuliahRepository
    ) {
        this.dosenRepository = dosenRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
    }

    public DosenDashboardSummaryDTO getDashboardSummary(String nidn) {
        return getDashboardSummary(nidn, null);
    }

    public DosenDashboardSummaryDTO getDashboardSummary(String nidn, String requestedSemester) {
        if (nidn == null || nidn.isBlank()) {
            throw DosenException.badRequest("Identitas dosen tidak ditemukan. Silakan login ulang.");
        }
        String targetNidn = nidn.trim();
        Dosen dosen = dosenRepository.findByNomorIndukDosen(targetNidn)
            .orElseThrow(() -> DosenException.notFound("Data dosen dengan NIDN " + targetNidn + " tidak ditemukan."));

        String email = dosen.getAkun() != null ? dosen.getAkun().getEmail() : null;
        Optional<String> activeSemester = (requestedSemester != null && !requestedSemester.isBlank())
            ? Optional.of(requestedSemester.trim())
            : resolveActiveSemesterCode();
        if (activeSemester.isEmpty()) {
            return new DosenDashboardSummaryDTO(
                dosen.getNomorIndukDosen(), dosen.getNama(), email, formatSemesterLabel(null), List.of()
            );
        }

        List<MataKuliahAjarItemDTO> items = new ArrayList<>();
        for (Kelas kelas : kelasRepository.findKelasDosenPadaSemester(dosen.getNomorIndukDosen(), activeSemester.get())) {
            items.addAll(buildItems(kelas, dosen.getNomorIndukDosen()));
        }

        return new DosenDashboardSummaryDTO(
            dosen.getNomorIndukDosen(),
            dosen.getNama(),
            email,
            formatSemesterLabel(activeSemester.get()),
            items
        );
    }

    /**
     * Satu baris per jadwal kuliah. Dosen yang hanya penanggung jawab atau koordinator (tidak mengajar sendiri)
     * melihat jadwal kuliah kelasnya. Kelas yang jadwalnya belum diimport tetap tampil, dengan ruangan dan waktu kosong.
     */
    private List<MataKuliahAjarItemDTO> buildItems(Kelas kelas, String nidn) {
        MataKuliah mk = kelas.getMataKuliahBuka().getMatakuliah();

        List<Kuliah> kuliahList = kuliahRepository.findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(kelas.getIdKelas(), nidn);
        if (kuliahList.isEmpty()) {
            kuliahList = kuliahRepository.findByKelas_IdKelas(kelas.getIdKelas());
        }

        List<MataKuliahAjarItemDTO> items = new ArrayList<>();
        if (kuliahList.isEmpty()) {
            items.add(new MataKuliahAjarItemDTO(
                kelas.getIdKelas(), mk.getIdMatkul(), mk.getNama(), kelas.getKodeKelas(), mk.getSks(),
                null, null, null, null
            ));
            return items;
        }
        for (Kuliah kuliah : kuliahList) {
            items.add(new MataKuliahAjarItemDTO(
                kelas.getIdKelas(), mk.getIdMatkul(), mk.getNama(), kelas.getKodeKelas(), mk.getSks(),
                kuliah.getRuangan(), kuliah.getHari(), kuliah.getJamMulai(), kuliah.getJamSelesai()
            ));
        }
        return items;
    }

    /** Semester aktif = semester terbaru pada mata kuliah yang dibuka (sama dengan halaman admin dan mahasiswa). */
    private Optional<String> resolveActiveSemesterCode() {
        return kelasRepository.findLatestSemesterOverall()
            .map(String::trim)
            .filter(code -> !code.isEmpty());
    }

    public static String formatSemesterLabel(String kodeSemester) {
        return SemesterAkademikResolver.formatSemesterLabel(kodeSemester);
    }
}
