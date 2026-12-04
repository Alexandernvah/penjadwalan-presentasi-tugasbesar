package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.MataKuliahAdminDTO;
import com.unpar.scheduler.dto.admin.MataKuliahPenggunaanDTO;
import com.unpar.scheduler.dto.admin.MataKuliahRequestDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdminMataKuliahService {

    private final MataKuliahRepository mataKuliahRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;

    public AdminMataKuliahService(
        MataKuliahRepository mataKuliahRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository
    ) {
        this.mataKuliahRepository = mataKuliahRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
    }

    @Transactional
    public MataKuliahAdminDTO tambah(MataKuliahRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String idMatkul = AdminInputValidator.kodeMatkulWajib(request.idMatkul());
        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama mata kuliah", 100);
        short sks = AdminInputValidator.sksWajib(request.sks());

        if (mataKuliahRepository.existsById(idMatkul)) {
            throw AdminException.conflict("Mata kuliah dengan kode '" + idMatkul + "' sudah terdaftar.");
        }

        MataKuliah tersimpan = mataKuliahRepository.save(new MataKuliah(idMatkul, nama, sks));
        return toDto(tersimpan);
    }

    @Transactional
    public MataKuliahAdminDTO ubah(String idMatkulPath, MataKuliahRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String idMatkul = AdminInputValidator.kodeMatkulWajib(idMatkulPath);
        MataKuliah mataKuliah = mataKuliahRepository.findById(idMatkul)
            .orElseThrow(() -> AdminException.notFound("Mata kuliah dengan kode '" + idMatkul + "' tidak ditemukan."));

        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama mata kuliah", 100);
        short sks = AdminInputValidator.sksWajib(request.sks());

        mataKuliah.setNama(nama);
        mataKuliah.setSks(sks);
        return toDto(mataKuliahRepository.save(mataKuliah));
    }

    @Transactional
    public void hapus(String idMatkulPath) {
        String idMatkul = AdminInputValidator.kodeMatkulWajib(idMatkulPath);
        MataKuliah mataKuliah = mataKuliahRepository.findById(idMatkul)
            .orElseThrow(() -> AdminException.notFound("Mata kuliah dengan kode '" + idMatkul + "' tidak ditemukan."));

        List<String> semesterPemakai = semesterPemakai(mataKuliah.getIdMatkul().trim());
        if (!semesterPemakai.isEmpty()) {
            throw AdminException.conflict(
                "Mata kuliah '" + mataKuliah.getIdMatkul().trim() + "' tidak dapat dihapus karena sudah pernah dibuka pada "
                    + semesterPemakai.stream()
                        .map(SemesterAkademikResolver::formatSemesterLabel)
                        .collect(Collectors.joining(", "))
                    + ". Hapus lebih dulu mata kuliah buka di semester tersebut."
            );
        }

        mataKuliahRepository.delete(mataKuliah);
    }

    /** Semester tempat mata kuliah ini pernah dibuka; dipakai UI untuk peringatan sebelum edit atau hapus. */
    public MataKuliahPenggunaanDTO penggunaan(String idMatkulPath) {
        String idMatkul = AdminInputValidator.kodeMatkulWajib(idMatkulPath);
        if (!mataKuliahRepository.existsById(idMatkul)) {
            throw AdminException.notFound("Mata kuliah dengan kode '" + idMatkul + "' tidak ditemukan.");
        }
        return new MataKuliahPenggunaanDTO(idMatkul, semesterPemakai(idMatkul));
    }

    private List<String> semesterPemakai(String idMatkul) {
        return mataKuliahBukaRepository.findDistinctSemesterByIdMatkul(idMatkul).stream()
            .map(String::trim)
            .sorted(Comparator.reverseOrder())
            .toList();
    }

    private static MataKuliahAdminDTO toDto(MataKuliah mk) {
        return new MataKuliahAdminDTO(mk.getIdMatkul().trim(), mk.getNama(), mk.getSks());
    }
}
