package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Ujian;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UjianRepository extends JpaRepository<Ujian, Integer> {

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE mkb.semesterAkademik = :semester
        ORDER BY u.tanggal ASC, u.jamMulai ASC, u.idUjian ASC
        """)
    List<Ujian> findBySemesterWithDetails(@Param("semester") String semester);

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE u.idUjian = :idUjian
        """)
    Optional<Ujian> findByIdWithDetails(@Param("idUjian") Integer idUjian);

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE u.tanggal = :tanggal
          AND LOWER(u.ruangan) = LOWER(:ruangan)
        """)
    List<Ujian> findByTanggalAndRuanganWithDetails(
        @Param("tanggal") LocalDate tanggal,
        @Param("ruangan") String ruangan
    );

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE u.tanggal = :tanggal
          AND mkb.idMatkulBuka IN :matkulBukaIds
        """)
    List<Ujian> findByTanggalAndMatkulBukaIds(
        @Param("tanggal") LocalDate tanggal,
        @Param("matkulBukaIds") Collection<Integer> matkulBukaIds
    );

    @Query("SELECT DISTINCT u.ruangan FROM Ujian u WHERE u.ruangan IS NOT NULL")
    List<String> findDistinctRuangan();

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE u.tanggal BETWEEN :startDate AND :endDate
          AND mkb.idMatkulBuka IN :matkulBukaIds
        """)
    List<Ujian> findByTanggalBetweenAndMatkulBukaIds(
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("matkulBukaIds") Collection<Integer> matkulBukaIds
    );

    @Query("SELECT u FROM Ujian u JOIN FETCH u.mataKuliahBuka WHERE u.mataKuliahBuka.idMatkulBuka IN :ids")
    List<Ujian> findAllByIdMatkulBukaIn(@Param("ids") Collection<Integer> ids);

    @Query("SELECT COUNT(u) FROM Ujian u WHERE TRIM(u.mataKuliahBuka.semesterAkademik) = :semester")
    long countBySemester(@Param("semester") String semester);

    @Query("""
        SELECT UPPER(TRIM(u.jenisUjian)), MIN(u.tanggal), MAX(u.tanggal)
        FROM Ujian u
        JOIN u.mataKuliahBuka mkb
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND u.tanggal IS NOT NULL
        GROUP BY UPPER(TRIM(u.jenisUjian))
        """)
    List<Object[]> findRentangTanggalUjianBySemester(@Param("semester") String semester);

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND u.tanggal BETWEEN :startDate AND :endDate
          AND mkb.idMatkulBuka IN :matkulBukaIds
        ORDER BY u.tanggal ASC, u.jamMulai ASC
        """)
    List<Ujian> findBySemesterAndTanggalBetweenAndMatkulBukaIds(
        @Param("semester") String semester,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("matkulBukaIds") Collection<Integer> matkulBukaIds
    );

    @Query("""
        SELECT DISTINCT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND u.tanggal BETWEEN :startDate AND :endDate
          AND mkb.idMatkulBuka IN (
              SELECT pk.kelas.mataKuliahBuka.idMatkulBuka
              FROM PesertaKelas pk
              WHERE pk.mahasiswa.npm = :npm
          )
        ORDER BY u.tanggal ASC, u.jamMulai ASC
        """)
    List<Ujian> findBySemesterAndTanggalBetweenForMahasiswaNpm(
        @Param("semester") String semester,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("npm") String npm
    );

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND u.tanggal = :tanggal
          AND LOWER(u.ruangan) = LOWER(:ruangan)
        """)
    List<Ujian> findBySemesterAndTanggalAndRuanganWithDetails(
        @Param("semester") String semester,
        @Param("tanggal") LocalDate tanggal,
        @Param("ruangan") String ruangan
    );

    @Query("""
        SELECT u FROM Ujian u
        JOIN FETCH u.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND u.tanggal = :tanggal
          AND mkb.idMatkulBuka IN :matkulBukaIds
        """)
    List<Ujian> findBySemesterAndTanggalAndMatkulBukaIds(
        @Param("semester") String semester,
        @Param("tanggal") LocalDate tanggal,
        @Param("matkulBukaIds") Collection<Integer> matkulBukaIds
    );

    boolean existsByMataKuliahBuka_IdMatkulBuka(Integer idMatkulBuka);
}
