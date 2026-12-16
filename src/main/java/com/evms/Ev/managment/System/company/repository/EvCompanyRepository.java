package com.evms.Ev.managment.System.company.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.entity.EvCompany;

import jakarta.persistence.LockModeType;

@Repository
public interface EvCompanyRepository extends JpaRepository<EvCompany, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EvCompany> findLockedByCompanyId(Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EvCompany> findLockedByCompanyIdAndStatus(Long accountId, AccountStatus status);

    Optional<EvCompany> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByRegistrationNumber(String registrationNumber);

    boolean existsByGstNumber(String gstNumber);

    Optional<EvCompany> findByCompanyIdAndStatus(Long companyId, AccountStatus status);

    Page<EvCompany> findByVerificationStatus(VerificationStatus verificationStatus, Pageable pageable);

    Page<EvCompany> findByStatus(AccountStatus status, Pageable pageable);

    Page<EvCompany> findByStatusAndVerificationStatus(
            AccountStatus status, VerificationStatus verificationStatus, Pageable pageable);

    Page<EvCompany> findByCityAndStateAndStatusAndVerificationStatus(
            String city, String state, AccountStatus status, VerificationStatus verificationStatus, Pageable pageable);

    long countByVerificationStatus(VerificationStatus verificationStatus);
}
