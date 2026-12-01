package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.MahasiswaAdminDTO;
import com.unpar.scheduler.dto.admin.MahasiswaRequestDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.AnggotaKelompokRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.repository.PesertaKelasRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AdminMahasiswaService {

    private final MahasiswaRepository mahasiswaRepository;
    private final AkunRepository akunRepository;
    private final PesertaKelasRepository pesertaKelasRepository;
    private final AnggotaKelompokRepository anggotaKelompokRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminMahasiswaService(
        MahasiswaRepository mahasiswaRepository,
        AkunRepository akunRepository,
        PesertaKelasRepository pesertaKelasRepository,
        AnggotaKelompokRepository anggotaKelompokRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.mahasiswaRepository = mahasiswaRepository;
        this.akunRepository = akunRepository;
        this.pesertaKelasRepository = pesertaKelasRepository;
        this.anggotaKelompokRepository = anggotaKelompokRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public MahasiswaAdminDTO tambah(MahasiswaRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String npm = AdminInputValidator.identitasWajib(request.npm(), "NPM");
        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama mahasiswa", 100);
        String email = AdminInputValidator.emailWajib(request.email());
        String passwordMentah = AdminInputValidator.passwordAtauDefault(request.password(), npm);
        boolean aktif = request.aktif() == null || request.aktif();

        if (mahasiswaRepository.findByIdWithAkun(npm).isPresent()) {
            throw AdminException.conflict("Mahasiswa dengan NPM '" + npm + "' sudah terdaftar.");
        }
        if (akunRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw AdminException.conflict("Email '" + email + "' sudah terdaftar pada akun lain.");
        }

        Akun akun = akunRepository.save(new Akun(null, email, passwordEncoder.encode(passwordMentah), Role.MAHASISWA, aktif));
        Mahasiswa mahasiswa = mahasiswaRepository.save(new Mahasiswa(npm, nama, akun));
        return toDto(mahasiswa);
    }

    @Transactional
    public MahasiswaAdminDTO ubah(String npmPath, MahasiswaRequestDTO request) {
        AdminInputValidator.wajibBody(request);
        String npm = AdminInputValidator.identitasWajib(npmPath, "NPM");
        Mahasiswa mahasiswa = mahasiswaRepository.findByIdWithAkun(npm)
            .orElseThrow(() -> AdminException.notFound("Mahasiswa dengan NPM '" + npm + "' tidak ditemukan."));

        String nama = AdminInputValidator.teksWajib(request.nama(), "Nama mahasiswa", 100);
        String email = AdminInputValidator.emailWajib(request.email());
        String passwordBaru = AdminInputValidator.passwordOpsional(request.password());

        Akun akun = mahasiswa.getAkun();
        akunRepository.findByEmailIgnoreCase(email).ifPresent(pemilik -> {
            if (!pemilik.getIdAkun().equals(akun.getIdAkun())) {
                throw AdminException.conflict("Email '" + email + "' sudah terdaftar pada akun lain.");
            }
        });

        mahasiswa.setNama(nama);
        akun.setEmail(email);
        if (request.aktif() != null) {
            akun.setAktif(request.aktif());
        }
        if (passwordBaru != null) {
            akun.setPassword(passwordEncoder.encode(passwordBaru));
        }

        akunRepository.save(akun);
        Mahasiswa tersimpan = mahasiswaRepository.save(mahasiswa);
        return toDto(tersimpan);
    }

    @Transactional
    public void hapus(String npmPath) {
        String npm = AdminInputValidator.identitasWajib(npmPath, "NPM");
        Mahasiswa mahasiswa = mahasiswaRepository.findByIdWithAkun(npm)
            .orElseThrow(() -> AdminException.notFound("Mahasiswa dengan NPM '" + npm + "' tidak ditemukan."));

        String npmBersih = mahasiswa.getNpm().trim();
        List<String> keterkaitan = new ArrayList<>();
        if (pesertaKelasRepository.existsByMahasiswa_Npm(npmBersih)) {
            keterkaitan.add("peserta kelas");
        }
        if (anggotaKelompokRepository.existsByMahasiswa_Npm(npmBersih)) {
            keterkaitan.add("anggota kelompok tugas besar");
        }
        if (!keterkaitan.isEmpty()) {
            throw AdminException.conflict(
                "Mahasiswa '" + mahasiswa.getNama() + "' tidak dapat dihapus karena masih terdaftar sebagai "
                    + String.join(" dan ", keterkaitan) + "."
            );
        }

        Akun akun = mahasiswa.getAkun();
        mahasiswaRepository.delete(mahasiswa);
        if (akun != null) {
            akunRepository.delete(akun);
        }
    }

    private static MahasiswaAdminDTO toDto(Mahasiswa mahasiswa) {
        Akun akun = mahasiswa.getAkun();
        return new MahasiswaAdminDTO(
            mahasiswa.getNpm().trim(),
            mahasiswa.getNama(),
            akun.getEmail(),
            akun.getIdAkun(),
            Boolean.TRUE.equals(akun.getAktif())
        );
    }
}
