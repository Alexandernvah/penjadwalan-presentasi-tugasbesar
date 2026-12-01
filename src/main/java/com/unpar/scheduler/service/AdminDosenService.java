package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.DosenAdminDTO;
import com.unpar.scheduler.dto.admin.DosenRequestDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AdminDosenService {

    private final DosenRepository dosenRepository;
    private final AkunRepository akunRepository;
    private final MataKuliahBukaRepository mataKuliahBukaRepository;
    private final KelasRepository kelasRepository;
    private final KuliahRepository kuliahRepository;
    private final PengawasUjianRepository pengawasUjianRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminDosenService(
        DosenRepository dosenRepository,
        AkunRepository akunRepository,
        MataKuliahBukaRepository mataKuliahBukaRepository,
        KelasRepository kelasRepository,
        KuliahRepository kuliahRepository,
        PengawasUjianRepository pengawasUjianRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.dosenRepository = dosenRepository;
        this.akunRepository = akunRepository;
        this.mataKuliahBukaRepository = mataKuliahBukaRepository;
        this.kelasRepository = kelasRepository;
        this.kuliahRepository = kuliahRepository;
        this.pengawasUjianRepository = pengawasUjianRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public DosenAdminDTO tambah(DosenRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String nid = AdminInputValidator.identitasWajib(request.nomorIndukDosen(), "Nomor induk dosen");
        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama dosen", 100);
        String email = AdminInputValidator.emailWajib(request.email());
        String passwordMentah = AdminInputValidator.passwordAtauDefault(request.password(), nid);
        boolean aktif = request.aktif() == null || request.aktif();

        if (dosenRepository.findByIdWithAkun(nid).isPresent()) {
            throw AdminException.conflict("Dosen dengan nomor induk '" + nid + "' sudah terdaftar.");
        }
        if (akunRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw AdminException.conflict("Email '" + email + "' sudah terdaftar pada akun lain.");
        }

        Akun akun = akunRepository.save(new Akun(null, email, passwordEncoder.encode(passwordMentah), Role.DOSEN, aktif));
        Dosen dosen = dosenRepository.save(new Dosen(nid, nama, akun));
        return toDto(dosen);
    }

    @Transactional
    public DosenAdminDTO ubah(String nomorIndukDosen, DosenRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String nid = AdminInputValidator.identitasWajib(nomorIndukDosen, "Nomor induk dosen");
        Dosen dosen = dosenRepository.findByIdWithAkun(nid)
            .orElseThrow(() -> AdminException.notFound("Dosen dengan nomor induk '" + nid + "' tidak ditemukan."));

        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama dosen", 100);
        String email = AdminInputValidator.emailWajib(request.email());
        String passwordBaru = AdminInputValidator.passwordOpsional(request.password());

        Akun akun = dosen.getAkun();
        akunRepository.findByEmailIgnoreCase(email).ifPresent(pemilik -> {
            if (!pemilik.getIdAkun().equals(akun.getIdAkun())) {
                throw AdminException.conflict("Email '" + email + "' sudah terdaftar pada akun lain.");
            }
        });

        dosen.setNama(nama);
        akun.setEmail(email);
        if (request.aktif() != null) {
            akun.setAktif(request.aktif());
        }
        if (passwordBaru != null) {
            akun.setPassword(passwordEncoder.encode(passwordBaru));
        }

        akunRepository.save(akun);
        Dosen tersimpan = dosenRepository.save(dosen);
        return toDto(tersimpan);
    }

    @Transactional
    public void hapus(String nomorIndukDosen) {
        String nid = AdminInputValidator.identitasWajib(nomorIndukDosen, "Nomor induk dosen");
        Dosen dosen = dosenRepository.findByIdWithAkun(nid)
            .orElseThrow(() -> AdminException.notFound("Dosen dengan nomor induk '" + nid + "' tidak ditemukan."));

        String nidBersih = dosen.getNomorIndukDosen().trim();
        List<String> keterkaitan = new ArrayList<>();
        if (mataKuliahBukaRepository.existsByKoordinator_NomorIndukDosen(nidBersih)) {
            keterkaitan.add("koordinator mata kuliah buka");
        }
        if (kelasRepository.existsByPenanggungJawab_NomorIndukDosen(nidBersih)) {
            keterkaitan.add("penanggung jawab kelas");
        }
        if (kuliahRepository.existsByDosenPengajar_NomorIndukDosen(nidBersih)) {
            keterkaitan.add("pengajar jadwal kuliah");
        }
        if (pengawasUjianRepository.existsByDosen_NomorIndukDosen(nidBersih)) {
            keterkaitan.add("pengawas ujian");
        }
        if (!keterkaitan.isEmpty()) {
            throw AdminException.conflict(
                "Dosen '" + dosen.getNama() + "' tidak dapat dihapus karena masih tercatat sebagai "
                    + String.join(", ", keterkaitan) + "."
            );
        }

        Akun akun = dosen.getAkun();
        dosenRepository.delete(dosen);
        if (akun != null) {
            akunRepository.delete(akun);
        }
    }

    private static DosenAdminDTO toDto(Dosen dosen) {
        Akun akun = dosen.getAkun();
        return new DosenAdminDTO(
            dosen.getNomorIndukDosen().trim(),
            dosen.getNama(),
            akun.getEmail(),
            akun.getIdAkun(),
            Boolean.TRUE.equals(akun.getAktif())
        );
    }
}
