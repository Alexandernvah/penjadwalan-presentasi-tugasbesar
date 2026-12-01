package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportRow;
import jakarta.persistence.EntityManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Dasar import data Dosen dan Mahasiswa: memvalidasi identitas/nama/email, menjaga keunikan
 * email (dalam file maupun terhadap database), dan membuat akun login untuk setiap
 * identitas baru (TC-AD.11). Identitas yang sudah ada dan datanya identik dilewati; bila
 * datanya berbeda, baris ditolak (ID harus baru) sehingga data lama tidak tertimpa. Akun yang
 * sudah ada tidak pernah di-reset passwordnya maupun diubah status aktifnya oleh import.
 */
abstract class AbstractAccountImportHandler implements ImportHandler {

    /** Password awal akun baru = nomor induk/NPM masing-masing, disimpan sebagai hash BCrypt. */
    private static final PasswordEncoder PENGHASH = new BCryptPasswordEncoder();

    /** Pandangan seragam atas entitas Dosen/Mahasiswa yang sudah tersimpan. */
    protected interface Profil {
        String nama();

        Akun akun();
    }

    private record Isian(int baris, String id, String nama, String email) {
    }

    private final AkunRepository akunRepository;
    private final EntityManager em;

    protected AbstractAccountImportHandler(AkunRepository akunRepository, EntityManager em) {
        this.akunRepository = akunRepository;
        this.em = em;
    }

    protected abstract Role role();

    /** Nama kolom identitas pada template (npm / nomorIndukDosen). */
    protected abstract String kolomIdentitas();

    /** Label untuk pesan kesalahan (NPM / Nomor induk dosen). */
    protected abstract String labelIdentitas();

    protected abstract Map<String, Profil> muatYangAda(Collection<String> id);

    /** Membuat entitas profil baru (belum dipersist). */
    protected abstract Object buatProfil(String id, String nama, Akun akun);

    @Override
    public ImportResultDTO proses(List<ImportRow> baris) {
        ImportErrors errors = new ImportErrors();
        List<Isian> sah = new ArrayList<>();
        Map<String, Integer> barisPerId = new HashMap<>();
        Map<String, Integer> barisPerEmail = new HashMap<>();

        for (ImportRow r : baris) {
            String id = r.identitas(kolomIdentitas(), errors);
            String nama = r.teksWajib("nama", 100, errors);
            String email = r.email("email", errors);

            if (id != null) {
                Integer sebelumnya = barisPerId.putIfAbsent(id, r.nomorBaris());
                if (sebelumnya != null) {
                    errors.add(r.nomorBaris(), kolomIdentitas(), labelIdentitas() + " '" + id
                        + "' duplikat dengan baris " + sebelumnya + " pada file yang sama.");
                    id = null;
                }
            }
            if (email != null) {
                Integer sebelumnya = barisPerEmail.putIfAbsent(email, r.nomorBaris());
                if (sebelumnya != null) {
                    errors.add(r.nomorBaris(), "email", "Email '" + email + "' sudah dipakai pada baris "
                        + sebelumnya + ". Email harus unik.");
                    email = null;
                }
            }
            if (id != null && nama != null && email != null) {
                sah.add(new Isian(r.nomorBaris(), id, nama, email));
            }
        }

        Map<String, Profil> ada = Map.of();
        if (!sah.isEmpty()) {
            ada = muatYangAda(sah.stream().map(Isian::id).collect(Collectors.toSet()));
            Map<String, Akun> emailDiDb = akunRepository
                .findAllByEmailLowerIn(sah.stream().map(Isian::email).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(a -> a.getEmail().toLowerCase(Locale.ROOT), a -> a, (a, b) -> a));

            for (Isian i : sah) {
                Profil profil = ada.get(i.id());
                if (profil != null) {
                    boolean sama = profil.nama().equals(i.nama())
                        && profil.akun().getEmail().equalsIgnoreCase(i.email());
                    if (!sama) {
                        errors.add(i.baris(), kolomIdentitas(), labelIdentitas() + " '" + i.id()
                            + "' sudah terdaftar atas nama '" + profil.nama() + "' (" + profil.akun().getEmail()
                            + ") dengan data berbeda. " + SARAN_ID_BARU);
                    }
                    continue;
                }
                if (emailDiDb.containsKey(i.email())) {
                    errors.add(i.baris(), "email", "Email '" + i.email()
                        + "' sudah terdaftar pada akun lain. Email harus unik.");
                }
            }
        }
        errors.throwIfAny();

        // Hash password hanya untuk akun baru; BCrypt mahal sehingga dihitung paralel (impor ~500 baris).
        Map<String, String> hash = Map.of();
        if (!sah.isEmpty()) {
            final Map<String, Profil> adaFinal = ada;
            hash = sah.parallelStream()
                .filter(i -> !adaFinal.containsKey(i.id()))
                .collect(Collectors.toMap(Isian::id, i -> PENGHASH.encode(i.id())));
        }

        ImportCounter hitung = new ImportCounter();
        for (Isian i : sah) {
            Profil profil = ada.get(i.id());
            if (profil == null) {
                Akun akun = new Akun(null, i.email(), hash.get(i.id()), role(), true);
                em.persist(akun);
                em.persist(buatProfil(i.id(), i.nama(), akun));
                hitung.dibuat();
                continue;
            }

            // Identitas sudah ada dengan data identik (data berbeda sudah ditolak di atas).
            hitung.tidakBerubah();
        }
        em.flush();

        String catatan = hitung.jumlahDibuat() > 0
            ? hitung.jumlahDibuat() + " akun baru dibuat. Password awal: " + labelIdentitas()
                + " masing-masing (tersimpan sebagai hash). Akun lama tidak diubah."
            : null;
        return hitung.hasil(jenis(), baris.size(), catatan);
    }
}
