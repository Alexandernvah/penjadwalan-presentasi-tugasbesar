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

    /**
     * Kelas yang menjadi tanggung jawab seorang dosen pada satu semester: dosen pengajar kuliah, penanggung jawab
     * (pemegang) kelas, atau koordinator mata kuliah. Penanggung jawab dan koordinator ikut dihitung supaya kelas
     * tetap muncul sebelum jadwal kuliahnya diimport.
     */
    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        JOIN mkb.koordinator koord
        LEFT JOIN k.penanggungJawab pj
        WHERE mkb.semesterAkademik = :semester
          AND (koord.nomorIndukDosen = :nidn
               OR pj.nomorIndukDosen = :nidn
               OR EXISTS (SELECT 1 FROM Kuliah kul
                          WHERE kul.kelas.idKelas = k.idKelas
                            AND kul.dosenPengajar.nomorIndukDosen = :nidn))
        ORDER BY mk.idMatkul ASC, k.kodeKelas ASC
        """)
    List<Kelas> findKelasDosenPadaSemester(@Param("nidn") String nidn, @Param("semester") String semester);

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE k.idKelas = :idKelas
        """)
    Optional<Kelas> findByIdWithDetails(@Param("idKelas") Integer idKelas);

    @Query("SELECT MAX(mkb.semesterAkademik) FROM MataKuliahBuka mkb")
    Optional<String> findLatestSemesterOverall();

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE mkb.semesterAkademik = :semesterTerbaru
        ORDER BY mk.idMatkul ASC, k.kodeKelas ASC
        """)
    List<Kelas> findBySemester(@Param("semesterTerbaru") String semesterTerbaru);

    @Query("""
        SELECT k FROM Kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE k.idKelas IN :daftarIdKelas
          AND mkb.semesterAkademik = :semesterTerbaru
        """)
    List<Kelas> findByIdsAndSemesterWithDetails(
        @Param("daftarIdKelas") Collection<Integer> daftarIdKelas,
        @Param("semesterTerbaru") String semesterTerbaru
    );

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
