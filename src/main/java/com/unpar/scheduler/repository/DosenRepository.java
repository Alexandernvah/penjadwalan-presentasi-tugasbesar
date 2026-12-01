package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Dosen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;

@Repository
public interface DosenRepository extends JpaRepository<Dosen, String> {

    Optional<Dosen> findByNomorIndukDosen(String nomorIndukDosen);

    Optional<Dosen> findByAkun_Email(String email);

    Optional<Dosen> findByAkun_IdAkun(Integer idAkun);

    @Query("SELECT d FROM Dosen d JOIN FETCH d.akun WHERE d.nomorIndukDosen IN :nid")
    List<Dosen> findAllWithAkunByNomorIndukDosenIn(@Param("nid") Collection<String> nid);

    @Query("SELECT d FROM Dosen d JOIN FETCH d.akun WHERE TRIM(d.nomorIndukDosen) = :nid")
    Optional<Dosen> findByIdWithAkun(@Param("nid") String nid);
}
