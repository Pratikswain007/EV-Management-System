package com.evms.Ev.managment.System.invoice;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

interface InvoiceRepository extends Repository<Invoice, Long> {
    Invoice saveAndFlush(Invoice invoice);

    Optional<Invoice> findByRequestIdAndWarrantyRequestIdIsNullAndClaimIdIsNullAndDraftKey(long requestId, String key);
    boolean existsByRequestIdAndWarrantyRequestIdIsNullAndClaimIdIsNullAndCancelledAtUtcIsNull(long requestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Invoice> findLockedByInvoiceIdAndCompanyId(long invoiceId, long companyId);

    Optional<Invoice> findByInvoiceIdAndCompanyId(long invoiceId, long companyId);
    Optional<Invoice> findByInvoiceIdAndCustomerIdAndIssueDateIsNotNull(long invoiceId, long customerId);
    Page<Invoice> findByCompanyId(long companyId, Pageable pageable);
    Page<Invoice> findByCustomerIdAndIssueDateIsNotNull(long customerId, Pageable pageable);
}
