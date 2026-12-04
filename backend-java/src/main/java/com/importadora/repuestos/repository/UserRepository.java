package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.UserEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByRoleAndActiveTrue(String role);

    Page<UserEntity> findByActiveOrderByEmailAsc(boolean active, Pageable pageable);

    Page<UserEntity> findByActiveAndEmailIgnoreCase(boolean active, String email, Pageable pageable);
}
