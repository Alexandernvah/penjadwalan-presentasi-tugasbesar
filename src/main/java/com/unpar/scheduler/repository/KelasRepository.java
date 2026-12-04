package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Kelas;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface KelasRepository extends JpaRepository<Kelas, Integer> {

    @Query("SELECT DISTINCT k FROM Kelas k JOIN k.mataKuliahBuka mkb JOIN Kuliah kul ON kul.kelas.idKelas = k.idKelas WHERE kul.dosenPengajar.nomorIndukDosen = :nidn AND mkb.semesterAkademik = :semester")
    List<Kelas> findClassesByLecturerAndSemester(@Param("nidn") String nidn, @Param("semester") String semester);

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE k.idKelas = :idKelas
        """)
    Optional<Kelas> findByIdWithDetails(@Param("idKelas") Integer idKelas);

    @Query("""
        SELECT MAX(mkb.semesterAkademik) FROM Kelas k
        JOIN k.mataKuliahBuka mkb
        JOIN Kuliah kul ON kul.kelas.idKelas = k.idKelas
        WHERE kul.dosenPengajar.nomorIndukDosen = :nidn
        """)
    Optional<String> findLatestSemesterByLecturer(@Param("nidn") String nidn);

    @Query("SELECT MAX(mkb.semesterAkademik) FROM MataKuliahBuka mkb")
    Optional<String> findLatestSemesterOverall();

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE mkb.semesterAkademik = :semester
        ORDER BY k.kodeKelas ASC
        """)
    List<Kelas> findBySemester(@Param("semester") String semester);

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE k.idKelas IN :idKelas
        """)
    List<Kelas> findByIdsWithDetails(@Param("idKelas") Collection<Integer> idKelas);

    @Query("SELECT k FROM Kelas k "
        + "JOIN FETCH k.mataKuliahBuka mkb "
        + "JOIN FETCH mkb.matakuliah "
        + "LEFT JOIN FETCH k.penanggungJawab "
        + "WHERE mkb.semesterAkademik IN :semesters")
    List<Kelas> findAllWithMatkulBySemesterIn(@Param("semesters") Collection<String> semesters);

    @Query("SELECT COUNT(k) FROM Kelas k WHERE TRIM(k.mataKuliahBuka.semesterAkademik) = :semester")
    long countBySemester(@Param("semester") String semester);

    boolean existsByPenanggungJawab_NomorIndukDosen(String nomorIndukDosen);

    boolean existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCase(Integer idMatkulBuka, String kodeKelas);

    boolean existsByMataKuliahBuka_IdMatkulBukaAndKodeKelasIgnoreCaseAndIdKelasNot(
        Integer idMatkulBuka,
        String kodeKelas,
        Integer idKelas
    );

    boolean existsByMataKuliahBuka_IdMatkulBukaAndIdKelasNot(Integer idMatkulBuka, Integer idKelas);

    @Query("SELECT UPPER(TRIM(k.kodeKelas)) FROM Kelas k WHERE k.mataKuliahBuka.idMatkulBuka = :idMatkulBuka")
    List<String> findKodeKelasByIdMatkulBuka(@Param("idMatkulBuka") Integer idMatkulBuka);
}
