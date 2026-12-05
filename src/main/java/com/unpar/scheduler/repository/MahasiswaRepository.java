package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Mahasiswa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

@Repository
public interface MahasiswaRepository extends JpaRepository<Mahasiswa, String> {

    Optional<Mahasiswa> findByNpm(String npm);

    Optional<Mahasiswa> findByAkun_IdAkun(Integer idAkun);

    Optional<Mahasiswa> findByAkun_EmailIgnoreCase(String email);

    // Mengunci baris mahasiswa agar dua submit input mata kuliah bersamaan diproses berurutan.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Mahasiswa m WHERE m.npm = :npm")
    Optional<Mahasiswa> findByNpmForUpdate(@Param("npm") String npm);

    @Query("SELECT m FROM Mahasiswa m JOIN FETCH m.akun WHERE m.npm IN :npm")
    List<Mahasiswa> findAllWithAkunByNpmIn(@Param("npm") Collection<String> npm);

    @Query("SELECT m FROM Mahasiswa m JOIN FETCH m.akun WHERE TRIM(m.npm) = :npm")
    Optional<Mahasiswa> findByIdWithAkun(@Param("npm") String npm);

    // Pencarian mahasiswa untuk halaman Peserta Kelas admin. :pola sudah huruf kecil dan berbentuk %kata%.
    @Query(value = """
        SELECT m FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
        ORDER BY m.npm ASC
        """,
        countQuery = """
        SELECT COUNT(m) FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
        """)
    Page<Mahasiswa> cariUntukPeserta(@Param("pola") String pola, Pageable pageable);

    @Query(value = """
        SELECT m FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
          AND EXISTS (SELECT 1 FROM PesertaKelas pk
                      WHERE pk.mahasiswa = m AND pk.kelas.mataKuliahBuka.semesterAkademik = :semester)
        ORDER BY m.npm ASC
        """,
        countQuery = """
        SELECT COUNT(m) FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
          AND EXISTS (SELECT 1 FROM PesertaKelas pk
                      WHERE pk.mahasiswa = m AND pk.kelas.mataKuliahBuka.semesterAkademik = :semester)
        """)
    Page<Mahasiswa> cariSudahMengisiKelas(
        @Param("pola") String pola,
        @Param("semester") String semester,
        Pageable pageable
    );

    @Query(value = """
        SELECT m FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
          AND NOT EXISTS (SELECT 1 FROM PesertaKelas pk
                          WHERE pk.mahasiswa = m AND pk.kelas.mataKuliahBuka.semesterAkademik = :semester)
        ORDER BY m.npm ASC
        """,
        countQuery = """
        SELECT COUNT(m) FROM Mahasiswa m
        WHERE (LOWER(m.npm) LIKE :pola OR LOWER(m.nama) LIKE :pola)
          AND NOT EXISTS (SELECT 1 FROM PesertaKelas pk
                          WHERE pk.mahasiswa = m AND pk.kelas.mataKuliahBuka.semesterAkademik = :semester)
        """)
    Page<Mahasiswa> cariBelumMengisiKelas(
        @Param("pola") String pola,
        @Param("semester") String semester,
        Pageable pageable
    );
}
