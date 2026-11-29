package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.AkunItemDTO;
import com.unpar.scheduler.dto.admin.AkunPageDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pengelolaan akun Dosen dan Mahasiswa oleh Admin: daftar akun dan perubahan status aktif.
 * Menonaktifkan akun hanya mengubah flag {@code aktif}; data pengguna tetap tersimpan (TC-AD.13).
 */
@Service
public class AdminAkunService {

    private static final Logger log = LoggerFactory.getLogger(AdminAkunService.class);

    private static final int UKURAN_DEFAULT = 10;
    private static final int UKURAN_MAKS = 100;

    private static final String SELECT = "SELECT a.idAkun, a.email, a.role, a.aktif, "
        + "d.nomorIndukDosen, d.nama, m.npm, m.nama";
    private static final String FROM = " FROM Akun a "
        + "LEFT JOIN Dosen d ON d.akun.idAkun = a.idAkun "
        + "LEFT JOIN Mahasiswa m ON m.akun.idAkun = a.idAkun";

    private final EntityManager em;
    private final AkunRepository akunRepository;

    public AdminAkunService(EntityManager em, AkunRepository akunRepository) {
        this.em = em;
        this.akunRepository = akunRepository;
    }

    @Transactional(readOnly = true)
    public AkunPageDTO daftar(String peran, String status, String kataKunci, int halaman, int ukuran) {
        Role role = parseRole(peran);
        Boolean aktif = parseStatus(status);

        String q = kataKunci == null ? "" : kataKunci.trim().toLowerCase(Locale.ROOT);
        if (q.length() > 100) {
            q = q.substring(0, 100);
        }
        int halamanAman = Math.max(halaman, 1);
        int ukuranAman = ukuran <= 0 ? UKURAN_DEFAULT : Math.min(ukuran, UKURAN_MAKS);

        StringBuilder where = new StringBuilder(" WHERE (LOWER(a.email) LIKE :q "
            + "OR LOWER(COALESCE(d.nama, '')) LIKE :q OR LOWER(COALESCE(m.nama, '')) LIKE :q "
            + "OR LOWER(COALESCE(d.nomorIndukDosen, '')) LIKE :q OR LOWER(COALESCE(m.npm, '')) LIKE :q)");
        if (role != null) {
            where.append(" AND a.role = :role");
        }
        if (aktif != null) {
            where.append(" AND a.aktif = :aktif");
        }

        Query hitung = em.createQuery("SELECT COUNT(a)" + FROM + where);
        Query isi = em.createQuery(SELECT + FROM + where + " ORDER BY a.idAkun");
        for (Query query : List.of(hitung, isi)) {
            query.setParameter("q", "%" + q + "%");
            if (role != null) {
                query.setParameter("role", role);
            }
            if (aktif != null) {
                query.setParameter("aktif", aktif);
            }
        }
        isi.setFirstResult((halamanAman - 1) * ukuranAman);
        isi.setMaxResults(ukuranAman);

        long total = ((Number) hitung.getSingleResult()).longValue();
        List<AkunItemDTO> akun = new ArrayList<>();
        for (Object hasil : isi.getResultList()) {
            akun.add(petakan((Object[]) hasil));
        }
        int totalHalaman = (int) Math.max(1, (total + ukuranAman - 1) / ukuranAman);
        return new AkunPageDTO(akun, halamanAman, ukuranAman, total, totalHalaman);
    }

    @Transactional
    public AkunItemDTO ubahStatus(Integer idAkun, Boolean aktif) {
        if (aktif == null) {
            throw AdminException.badRequest("Status akun (aktif) wajib diisi.");
        }
        Akun akun = akunRepository.findById(idAkun)
            .orElseThrow(() -> AdminException.notFound("Akun dengan ID " + idAkun + " tidak ditemukan."));

        boolean menonaktifkanAdminTerakhir = !aktif
            && akun.getRole() == Role.ADMIN
            && Boolean.TRUE.equals(akun.getAktif())
            && akunRepository.countByRoleAndAktif(Role.ADMIN, true) <= 1;
        if (menonaktifkanAdminTerakhir) {
            throw AdminException.conflict("Akun Admin aktif terakhir tidak dapat dinonaktifkan agar sistem tetap dapat dikelola.");
        }

        akun.setAktif(aktif);
        akunRepository.save(akun);
        log.info("Status akun id={} role={} diubah menjadi {}", akun.getIdAkun(), akun.getRole(), aktif ? "aktif" : "nonaktif");

        Object hasil = em.createQuery(SELECT + FROM + " WHERE a.idAkun = :id")
            .setParameter("id", idAkun)
            .getSingleResult();
        return petakan((Object[]) hasil);
    }

    private AkunItemDTO petakan(Object[] n) {
        String nidDosen = (String) n[4];
        String namaDosen = (String) n[5];
        String npm = (String) n[6];
        String namaMhs = (String) n[7];

        String identitas = nidDosen != null ? nidDosen.trim() : (npm != null ? npm.trim() : "-");
        String nama = namaDosen != null ? namaDosen : (namaMhs != null ? namaMhs : "Administrator");
        return new AkunItemDTO((Integer) n[0], identitas, nama, (String) n[1], ((Role) n[2]).name(), (Boolean) n[3]);
    }

    private Role parseRole(String peran) {
        if (peran == null || peran.isBlank() || peran.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return Role.valueOf(peran.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw AdminException.badRequest("Peran tidak dikenal. Gunakan ADMIN, DOSEN, atau MAHASISWA.");
        }
    }

    private Boolean parseStatus(String status) {
        if (status == null || status.isBlank() || status.equalsIgnoreCase("ALL")) {
            return null;
        }
        return switch (status.trim().toUpperCase(Locale.ROOT)) {
            case "AKTIF" -> Boolean.TRUE;
            case "NONAKTIF" -> Boolean.FALSE;
            default -> throw AdminException.badRequest("Status tidak dikenal. Gunakan AKTIF atau NONAKTIF.");
        };
    }
}
