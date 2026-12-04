package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.MataKuliahBuka;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MataKuliahBukaRepository extends JpaRepository<MataKuliahBuka, Integer> {

    @Query("SELECT mkb FROM MataKuliahBuka mkb "
        + "JOIN FETCH mkb.matakuliah "
        + "JOIN FETCH mkb.koordinator "
        + "WHERE mkb.semesterAkademik IN :semesters")
    List<MataKuliahBuka> findAllBySemesterIn(@Param("semesters") Collection<String> semesters);

    @Query("SELECT DISTINCT mkb.semesterAkademik FROM MataKuliahBuka mkb ORDER BY mkb.semesterAkademik DESC")
    List<String> findDistinctSemester();

    @Query("SELECT mkb FROM MataKuliahBuka mkb "
        + "JOIN FETCH mkb.matakuliah mk "
        + "JOIN FETCH mkb.koordinator "
        + "WHERE mkb.idMatkulBuka = :idMatkulBuka")
    Optional<MataKuliahBuka> findByIdWithDetails(@Param("idMatkulBuka") Integer idMatkulBuka);

    @Query("SELECT mkb FROM MataKuliahBuka mkb "
        + "JOIN FETCH mkb.matakuliah mk "
        + "JOIN FETCH mkb.koordinator "
        + "WHERE UPPER(mk.idMatkul) = UPPER(:idMatkul) AND TRIM(mkb.semesterAkademik) = :semester")
    Optional<MataKuliahBuka> findByMatkulAndSemesterWithDetails(
        @Param("idMatkul") String idMatkul,
        @Param("semester") String semester
    );

    boolean existsByKoordinator_NomorIndukDosen(String nomorIndukDosen);

    boolean existsByMatakuliah_IdMatkul(String idMatkul);

    @Query("SELECT DISTINCT TRIM(mkb.semesterAkademik) FROM MataKuliahBuka mkb WHERE mkb.matakuliah.idMatkul = :idMatkul")
    List<String> findDistinctSemesterByIdMatkul(@Param("idMatkul") String idMatkul);
}
