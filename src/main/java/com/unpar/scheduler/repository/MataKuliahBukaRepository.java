package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.MataKuliahBuka;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MataKuliahBukaRepository extends JpaRepository<MataKuliahBuka, Integer> {

    @Query("SELECT mkb FROM MataKuliahBuka mkb "
        + "JOIN FETCH mkb.matakuliah "
        + "JOIN FETCH mkb.koordinator "
        + "WHERE mkb.semesterAkademik IN :semesters")
    List<MataKuliahBuka> findAllBySemesterIn(@Param("semesters") Collection<String> semesters);

    @Query("SELECT DISTINCT mkb.semesterAkademik FROM MataKuliahBuka mkb ORDER BY mkb.semesterAkademik DESC")
    List<String> findDistinctSemester();
}
