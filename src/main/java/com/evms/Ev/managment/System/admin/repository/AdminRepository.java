package com.evms.Ev.managment.System.admin.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.admin.entity.Admin;

import jakarta.persistence.LockModeType;

@Repository
public interface AdminRepository extends JpaRepository<Admin, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Admin> findLockedByAdminIdAndStatus(Long accountId, AccountStatus status);

    Optional<Admin> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<Admin> findByAdminIdAndStatus(Long adminId, AccountStatus status);

    Page<Admin> findByStatus(AccountStatus status, Pageable pageable);

    long countByStatus(AccountStatus status);
}
