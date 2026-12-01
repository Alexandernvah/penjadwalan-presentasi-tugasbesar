package com.unpar.scheduler.repository;

import com.unpar.scheduler.model.entity.Akun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.unpar.scheduler.model.entity.Role;
import java.util.Collection;
import java.util.List;

@Repository
public interface AkunRepository extends JpaRepository<Akun, Integer> {

    Optional<Akun> findByEmailIgnoreCase(String email);

    /**
     * Mencari akun berdasarkan email tanpa membedakan huruf besar/kecil (untuk import data master).
     * Parameter harus sudah berupa huruf kecil.
     */
    @Query("SELECT a FROM Akun a WHERE LOWER(a.email) IN :emails")
    List<Akun> findAllByEmailLowerIn(@Param("emails") Collection<String> emails);

    long countByRoleAndAktif(Role role, Boolean aktif);
}
