package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Kuliah;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface KuliahRepository extends JpaRepository<Kuliah, Integer> {

    List<Kuliah> findByKelas_IdKelasAndDosenPengajar_NomorIndukDosen(Integer idKelas, String nomorIndukDosen);

    List<Kuliah> findByKelas_IdKelas(Integer idKelas);

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND d.nomorIndukDosen IN :dosenIds
        """)
    List<Kuliah> findByHariAndDosenIdsWithDetails(
        @Param("hari") Short hari,
        @Param("dosenIds") Collection<String> dosenIds
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND k.idKelas IN :kelasIds
        """)
    List<Kuliah> findByHariAndKelasIdsWithDetails(
        @Param("hari") Short hari,
        @Param("kelasIds") Collection<Integer> kelasIds
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND LOWER(kul.ruangan) = LOWER(:ruangan)
        """)
    List<Kuliah> findByHariAndRuanganWithDetails(
        @Param("hari") Short hari,
        @Param("ruangan") String ruangan
    );

    @Query("SELECT DISTINCT kul.ruangan FROM Kuliah kul WHERE kul.ruangan IS NOT NULL")
    List<String> findDistinctRuangan();

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE d.nomorIndukDosen IN :dosenIds
        """)
    List<Kuliah> findByDosenIdsWithDetails(@Param("dosenIds") Collection<String> dosenIds);

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE k.idKelas IN :kelasIds
        """)
    List<Kuliah> findByKelasIdsWithDetails(@Param("kelasIds") Collection<Integer> kelasIds);

    @Query("SELECT ku FROM Kuliah ku JOIN FETCH ku.dosenPengajar WHERE ku.kelas.idKelas IN :idKelas")
    List<Kuliah> findAllByIdKelasIn(@Param("idKelas") Collection<Integer> idKelas);

    @Query("SELECT COUNT(ku) FROM Kuliah ku WHERE TRIM(ku.kelas.mataKuliahBuka.semesterAkademik) = :semester")
    long countBySemester(@Param("semester") String semester);

    @Query("""
        SELECT ku FROM Kuliah ku
        JOIN FETCH ku.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH ku.dosenPengajar d
        WHERE ku.idKuliah = :idKuliah
        """)
    Optional<Kuliah> findByIdWithDetails(@Param("idKuliah") Integer idKuliah);

    @Query("""
        SELECT ku FROM Kuliah ku
        JOIN FETCH ku.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH ku.dosenPengajar d
        WHERE TRIM(mkb.semesterAkademik) = :semester
          AND ku.hari = :hari
        ORDER BY ku.jamMulai ASC, ku.idKuliah ASC
        """)
    List<Kuliah> findBySemesterAndHariWithDetails(@Param("semester") String semester, @Param("hari") Short hari);

    @Query("""
        SELECT ku FROM Kuliah ku
        JOIN FETCH ku.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH ku.dosenPengajar d
        WHERE TRIM(mkb.semesterAkademik) = :semester
        ORDER BY ku.hari ASC, ku.jamMulai ASC, ku.idKuliah ASC
        """)
    List<Kuliah> findBySemesterWithDetails(@Param("semester") String semester);

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND d.nomorIndukDosen IN :dosenIds
          AND TRIM(mkb.semesterAkademik) = :semester
        """)
    List<Kuliah> findByHariAndDosenIdsAndSemesterWithDetails(
        @Param("hari") Short hari,
        @Param("dosenIds") Collection<String> dosenIds,
        @Param("semester") String semester
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND k.idKelas IN :kelasIds
          AND TRIM(mkb.semesterAkademik) = :semester
        """)
    List<Kuliah> findByHariAndKelasIdsAndSemesterWithDetails(
        @Param("hari") Short hari,
        @Param("kelasIds") Collection<Integer> kelasIds,
        @Param("semester") String semester
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE kul.hari = :hari
          AND LOWER(kul.ruangan) = LOWER(:ruangan)
          AND TRIM(mkb.semesterAkademik) = :semester
        """)
    List<Kuliah> findByHariAndRuanganAndSemesterWithDetails(
        @Param("hari") Short hari,
        @Param("ruangan") String ruangan,
        @Param("semester") String semester
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE d.nomorIndukDosen IN :dosenIds
          AND TRIM(mkb.semesterAkademik) = :semester
        ORDER BY kul.hari ASC, kul.jamMulai ASC
        """)
    List<Kuliah> findByDosenIdsAndSemesterWithDetails(
        @Param("dosenIds") Collection<String> dosenIds,
        @Param("semester") String semester
    );

    @Query("""
        SELECT kul FROM Kuliah kul
        JOIN FETCH kul.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN FETCH kul.dosenPengajar d
        WHERE k.idKelas IN :kelasIds
          AND TRIM(mkb.semesterAkademik) = :semester
        ORDER BY kul.hari ASC, kul.jamMulai ASC
        """)
    List<Kuliah> findByKelasIdsAndSemesterWithDetails(
        @Param("kelasIds") Collection<Integer> kelasIds,
        @Param("semester") String semester
    );

    boolean existsByDosenPengajar_NomorIndukDosen(String nomorIndukDosen);

    void deleteByKelas_IdKelas(Integer idKelas);
}
