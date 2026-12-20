package com.evms.Ev.managment.System.installation.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;

import jakarta.persistence.LockModeType;

public interface InstallationRequestRepository extends JpaRepository<InstallationRequest, Long> {

    @EntityGraph(attributePaths = "company")
    Page<InstallationRequest> findByCompany_CompanyId(Long companyId, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Page<InstallationRequest> findByCompany_CompanyIdAndStatus(
            Long companyId, InstallationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Optional<InstallationRequest> findByRequestIdAndCompany_CompanyId(Long requestId, Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InstallationRequest> findLockedByRequestIdAndCompany_CompanyId(Long requestId, Long companyId);

    @EntityGraph(attributePaths = "company")
    Page<InstallationRequest> findByCustomer_CustomerId(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Page<InstallationRequest> findByCustomer_CustomerIdAndStatus(
            Long customerId, InstallationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Optional<InstallationRequest> findByRequestIdAndCustomer_CustomerId(Long requestId, Long customerId);

    @EntityGraph(attributePaths = "company")
    Optional<InstallationRequest> findByCustomer_CustomerIdAndIdempotencyKey(Long customerId, String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InstallationRequest> findLockedByRequestIdAndCustomer_CustomerId(Long requestId, Long customerId);
}
