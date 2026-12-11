package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Presentasi;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface PresentasiRepository extends JpaRepository<Presentasi, Integer> {

    boolean existsByKelompok_IdKelompok(Integer idKelompok);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE mkb.semesterAkademik = :semesterTerbaru
          AND kel.idKelompok IN (SELECT ak.kelompok.idKelompok FROM AnggotaKelompok ak WHERE ak.mahasiswa.npm = :npm)
        ORDER BY p.tanggal ASC, p.jamMulai ASC, p.idPresentasi ASC
        """)
    List<Presentasi> findByMahasiswaNpmAndSemester(
        @Param("npm") String npm,
        @Param("semesterTerbaru") String semesterTerbaru
    );

    @Modifying
    @Query("DELETE FROM Presentasi p WHERE p.kelompok.idKelompok = :idKelompok")
    void deleteByKelompokId(@Param("idKelompok") Integer idKelompok);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE k.idKelas = :idKelas
        """)
    List<Presentasi> findByKelasIdWithDetails(@Param("idKelas") Integer idKelas);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE p.tanggal = :tanggal
        """)
    List<Presentasi> findByTanggalWithDetails(@Param("tanggal") LocalDate tanggal);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE p.tanggal = :tanggal
          AND LOWER(p.ruangan) = LOWER(:ruangan)
        """)
    List<Presentasi> findByTanggalAndRuanganWithDetails(
        @Param("tanggal") LocalDate tanggal,
        @Param("ruangan") String ruangan
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE p.tanggal = :tanggal
          AND kel.idKelompok IN :kelompokIds
        """)
    List<Presentasi> findByTanggalAndKelompokIdsWithDetails(
        @Param("tanggal") LocalDate tanggal,
        @Param("kelompokIds") Collection<Integer> kelompokIds
    );

    @Query("SELECT DISTINCT p.ruangan FROM Presentasi p WHERE p.ruangan IS NOT NULL")
    List<String> findDistinctRuangan();

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE p.tanggal BETWEEN :startDate AND :endDate
        """)
    List<Presentasi> findByTanggalBetweenWithDetails(
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE k.idKelas IN :kelasIds
        ORDER BY p.tanggal ASC, p.jamMulai ASC
        """)
    List<Presentasi> findByKelasIdsWithDetails(@Param("kelasIds") Collection<Integer> kelasIds);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE mkb.semesterAkademik = :semester
        ORDER BY p.tanggal ASC, p.jamMulai ASC
        """)
    List<Presentasi> findBySemesterWithDetails(@Param("semester") String semester);

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal BETWEEN :startDate AND :endDate
        ORDER BY p.tanggal ASC, p.jamMulai ASC
        """)
    List<Presentasi> findBySemesterAndTanggalBetweenWithDetails(
        @Param("semester") String semester,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal BETWEEN :startDate AND :endDate
          AND k.idKelas IN :kelasIds
        ORDER BY p.tanggal ASC, p.jamMulai ASC
        """)
    List<Presentasi> findBySemesterAndTanggalBetweenAndKelasIdsWithDetails(
        @Param("semester") String semester,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("kelasIds") Collection<Integer> kelasIds
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal BETWEEN :startDate AND :endDate
          AND kel.idKelompok IN (SELECT ak.kelompok.idKelompok FROM AnggotaKelompok ak WHERE ak.mahasiswa.npm = :npm)
        ORDER BY p.tanggal ASC, p.jamMulai ASC
        """)
    List<Presentasi> findBySemesterAndTanggalBetweenAndMahasiswaNpm(
        @Param("semester") String semester,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("npm") String npm
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal = :tanggal
        """)
    List<Presentasi> findBySemesterAndTanggalWithDetails(
        @Param("semester") String semester,
        @Param("tanggal") LocalDate tanggal
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal = :tanggal
          AND LOWER(p.ruangan) = LOWER(:ruangan)
        """)
    List<Presentasi> findBySemesterAndTanggalAndRuanganWithDetails(
        @Param("semester") String semester,
        @Param("tanggal") LocalDate tanggal,
        @Param("ruangan") String ruangan
    );

    @Query("""
        SELECT p FROM Presentasi p
        JOIN FETCH p.kelompok kel
        JOIN FETCH kel.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND p.tanggal = :tanggal
          AND kel.idKelompok IN :kelompokIds
        """)
    List<Presentasi> findBySemesterAndTanggalAndKelompokIdsWithDetails(
        @Param("semester") String semester,
        @Param("tanggal") LocalDate tanggal,
        @Param("kelompokIds") Collection<Integer> kelompokIds
    );

    @Query("""
        SELECT MIN(p.tanggal) FROM Presentasi p
        WHERE TRIM(p.kelompok.kelas.mataKuliahBuka.semesterAkademik) = :semester
        """)
    LocalDate findEarliestTanggalBySemester(@Param("semester") String semester);

    @Query("SELECT p.kelompok.idKelompok FROM Presentasi p WHERE p.kelompok.idKelompok IN :kelompokIds")
    List<Integer> findKelompokIdsYangTerjadwal(@Param("kelompokIds") Collection<Integer> kelompokIds);
}
