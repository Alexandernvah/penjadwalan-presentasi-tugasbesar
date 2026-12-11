package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.PesertaKelas;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PesertaKelasRepository extends JpaRepository<PesertaKelas, Integer> {

    @Query("""
        SELECT pk FROM PesertaKelas pk
        JOIN FETCH pk.mahasiswa m
        JOIN FETCH pk.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE m.npm IN :npms
        """)
    List<PesertaKelas> findByMahasiswaNpmInWithDetails(@Param("npms") Collection<String> npms);

    @Query("""
        SELECT pk FROM PesertaKelas pk
        JOIN FETCH pk.mahasiswa m
        JOIN FETCH pk.kelas k
        WHERE k.idKelas IN :kelasIds
        ORDER BY m.npm ASC
        """)
    List<PesertaKelas> findByKelasIdsWithMahasiswa(@Param("kelasIds") Collection<Integer> kelasIds);

    @Query("""
        SELECT pk FROM PesertaKelas pk
        JOIN FETCH pk.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        LEFT JOIN FETCH k.penanggungJawab pj
        LEFT JOIN FETCH mkb.koordinator koord
        WHERE pk.mahasiswa.npm = :npm
          AND mkb.semesterAkademik = :semesterTerbaru
        """)
    List<PesertaKelas> findByNpmAndSemesterWithDetails(
        @Param("npm") String npm,
        @Param("semesterTerbaru") String semesterTerbaru
    );

    @Query("""
        SELECT MAX(mkb.semesterAkademik) FROM PesertaKelas pk
        JOIN pk.kelas k
        JOIN k.mataKuliahBuka mkb
        WHERE pk.mahasiswa.npm = :npm
        """)
    Optional<String> findLatestSemesterByMahasiswaNpm(@Param("npm") String npm);

    boolean existsByMahasiswa_NpmAndKelas_IdKelas(String npm, Integer idKelas);

    boolean existsByMahasiswa_Npm(String npm);

    boolean existsByKelas_IdKelas(Integer idKelas);

    @Query("""
        SELECT pk FROM PesertaKelas pk
        JOIN FETCH pk.mahasiswa m
        JOIN FETCH pk.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE mkb.semesterAkademik = :semester
        ORDER BY m.npm ASC
        """)
    List<PesertaKelas> findBySemesterWithDetails(@Param("semester") String semester);

    @Query("""
        SELECT pk FROM PesertaKelas pk
        JOIN FETCH pk.mahasiswa m
        JOIN FETCH pk.kelas k
        JOIN FETCH k.mataKuliahBuka mkb
        JOIN FETCH mkb.matakuliah mk
        WHERE m.npm IN :npms AND mkb.semesterAkademik = :semester
        """)
    List<PesertaKelas> findByNpmInAndSemesterWithDetails(
        @Param("npms") Collection<String> npms,
        @Param("semester") String semester
    );

    @Query("""
        SELECT COUNT(DISTINCT pk.mahasiswa.npm) FROM PesertaKelas pk
        WHERE pk.kelas.mataKuliahBuka.semesterAkademik = :semester
        """)
    long countMahasiswaBySemester(@Param("semester") String semester);
}
