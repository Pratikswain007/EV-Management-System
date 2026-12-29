package com.evms.Ev.managment.System.invoice;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.enums.ConfirmationStatus;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.enums.QuotationStatus;
import com.evms.Ev.managment.System.installation.repository.CompletionReportRepository;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationAccess;
import com.evms.Ev.managment.System.payment.PaymentBalances;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InvoiceService {
    private final NotificationEvents events;
    private static final ZoneId BILLING_ZONE = ZoneId.of("Asia/Kolkata");
    private final CompanyInstallationAccess access;
    private final CompletionReportRepository reports;
    private final InvoiceRepository invoices;
    private final PaymentBalances balances;

    @Transactional
    public InvoiceResponse draft(long companyId, long requestId, String key) {
        var request = access.lockAssignedRequest(companyId, requestId);
        var existing = invoices.findByRequestIdAndWarrantyRequestIdIsNullAndClaimIdIsNullAndDraftKey(requestId, key);
        if (existing.isPresent()) {
            return response(existing.get());
        }
        if (invoices.existsByRequestIdAndWarrantyRequestIdIsNullAndClaimIdIsNullAndCancelledAtUtcIsNull(requestId)) {
            throw conflict("This installation already has an active invoice.");
        }
        if (request.getStatus() != InstallationStatus.COMPLETED || request.getQuotation() == null
                || request.getQuotation().getStatus() != QuotationStatus.APPROVED) {
            throw conflict("Billing requires a completed installation and approved quotation.");
        }
        var report = reports.findFirstByRequestIdOrderByReportVersionDesc(requestId)
                .filter(r -> r.getConfirmationStatus() == ConfirmationStatus.CONFIRMED)
                .orElseThrow(() -> conflict("The customer must confirm the latest completion report."));
        var invoice = new Invoice(request, report.getReportId(), key, nowUtc());
        return response(invoices.saveAndFlush(invoice));
    }

    @Transactional
    public InvoiceResponse issue(long companyId, long id, LocalDate dueDate) {
        var invoice = lock(companyId, id);
        if (invoice.getCancelledAtUtc() != null) {
            throw conflict("A cancelled draft cannot be issued.");
        }
        if (invoice.getIssueDate() != null) {
            if (!dueDate.equals(invoice.getDueDate())) {
                throw conflict("An issued invoice cannot be changed.");
            }
            return response(invoice);
        }
        var today = LocalDate.now(BILLING_ZONE);
        if (dueDate.isBefore(today) || dueDate.getYear() > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid due date on or after issue.");
        }
        invoice.issue(today, dueDate);
        events.record("CUSTOMER:" + invoice.getCustomerId(), "INVOICE_ISSUED", "INVOICE", id);
        return InvoiceResponse.from(invoice, today, PaymentBalances.Totals.ZERO);
    }

    @Transactional
    public InvoiceResponse cancel(long companyId, long id) {
        var invoice = lock(companyId, id);
        if (invoice.getIssueDate() != null) {
            throw conflict("Only drafts can be cancelled.");
        }
        if (invoice.getCancelledAtUtc() == null) {
            invoice.cancel(nowUtc());
        }
        return response(invoice);
    }

    private Invoice lock(long companyId, long id) {
        access.lockVerifiedCompany(companyId);
        return invoices.findLockedByInvoiceIdAndCompanyId(id, companyId).orElseThrow(InvoiceService::missing);
    }

    public InvoiceResponse companyInvoice(long companyId, long id) {
        return response(invoices.findByInvoiceIdAndCompanyId(id, companyId).orElseThrow(InvoiceService::missing));
    }

    public InvoiceResponse customerInvoice(long customerId, long id) {
        return response(invoices.findByInvoiceIdAndCustomerIdAndIssueDateIsNotNull(id, customerId)
                .orElseThrow(InvoiceService::missing));
    }

    public Page<InvoiceResponse> companyHistory(long companyId, Pageable page) {
        return history(invoices.findByCompanyId(companyId, page));
    }

    public Page<InvoiceResponse> customerHistory(long customerId, Pageable page) {
        return history(invoices.findByCustomerIdAndIssueDateIsNotNull(customerId, page));
    }

    private Page<InvoiceResponse> history(Page<Invoice> page) {
        var totals = balances.forInvoices(page.stream().map(Invoice::getInvoiceId).toList());
        var today = LocalDate.now(BILLING_ZONE);
        return page.map(invoice -> InvoiceResponse.from(invoice, today,
                totals.getOrDefault(invoice.getInvoiceId(), PaymentBalances.Totals.ZERO)));
    }

    private InvoiceResponse response(Invoice invoice) {
        return InvoiceResponse.from(invoice, LocalDate.now(BILLING_ZONE), balances.forInvoice(invoice.getInvoiceId()));
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Invoice not found.");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
