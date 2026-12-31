package com.evms.Ev.managment.System.installation.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;

import jakarta.persistence.LockModeType;

public interface InstallationRequestRepository extends JpaRepository<InstallationRequest, Long> {

    boolean existsByRequestIdAndCompany_CompanyId(long requestId, long companyId);

    boolean existsByRequestIdAndCustomer_CustomerId(long requestId, long customerId);

    @EntityGraph(attributePaths = {"company", "technician"})
    @Query("""
            select r from InstallationRequest r
            where r.company.companyId = :companyId
              and r.startsAtUtc < :windowEnd and r.endsAtUtc > :windowStart
            """)
    Page<InstallationRequest> calendar(long companyId, LocalDateTime windowStart,
            LocalDateTime windowEnd, Pageable pageable);

    @Query("""
            select count(r) from InstallationRequest r
            where r.technician.technicianId = :technicianId and r.requestId <> :requestId
              and r.completedAtUtc is null
              and r.startsAtUtc < :windowEnd and r.endsAtUtc > :windowStart
            """)
    long countOverlaps(long technicianId, long requestId, LocalDateTime windowStart, LocalDateTime windowEnd);

    @Query(value = """
            SELECT COUNT(*) FROM warranty_claim_history h JOIN warranty_claims c ON c.id=h.claim_id
            WHERE h.technician_id=:technicianId AND c.status IN ('SERVICE_SCHEDULED','IN_SERVICE')
              AND h.scheduled_at<:windowEnd AND h.service_ends_at>:windowStart
              AND h.version=(SELECT MAX(x.version) FROM warranty_claim_history x
                  WHERE x.claim_id=c.id AND x.action_name='schedule-service')
            """, nativeQuery = true)
    long countWarrantyOverlaps(long technicianId, LocalDateTime windowStart, LocalDateTime windowEnd);

    boolean existsByTechnician_TechnicianIdAndStatus(long technicianId, InstallationStatus status);

    @Query("""
            select count(r) from InstallationRequest r
            where r.technician.technicianId = :technicianId
              and r.completedAtUtc is null
              and (r.startedAtUtc is not null or r.endsAtUtc > :now)
            """)
    long countOpenVisits(long technicianId, LocalDateTime now);

    @EntityGraph(attributePaths = {"company", "technician"})
    Page<InstallationRequest> findByCompany_CompanyId(Long companyId, Pageable pageable);

    @EntityGraph(attributePaths = {"company", "technician"})
    Page<InstallationRequest> findByCompany_CompanyIdAndStatus(
            Long companyId, InstallationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"company", "technician"})
    Optional<InstallationRequest> findByRequestIdAndCompany_CompanyId(Long requestId, Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InstallationRequest> findLockedByRequestIdAndCompany_CompanyId(Long requestId, Long companyId);

    @EntityGraph(attributePaths = {"company", "technician"})
    Page<InstallationRequest> findByCustomer_CustomerId(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"company", "technician"})
    Page<InstallationRequest> findByCustomer_CustomerIdAndStatus(
            Long customerId, InstallationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"company", "technician"})
    Optional<InstallationRequest> findByRequestIdAndCustomer_CustomerId(Long requestId, Long customerId);

    @EntityGraph(attributePaths = {"company", "technician"})
    Optional<InstallationRequest> findByCustomer_CustomerIdAndIdempotencyKey(Long customerId, String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InstallationRequest> findLockedByRequestIdAndCustomer_CustomerId(Long requestId, Long customerId);
}
