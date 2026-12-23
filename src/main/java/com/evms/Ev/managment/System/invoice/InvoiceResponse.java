package com.evms.Ev.managment.System.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

public record InvoiceResponse(long invoiceId, String invoiceNumber, long requestId, long reportId,
        String companyName, String gstNumber, String customerName, String serviceAddress,
        String currency, Map<String, BigDecimal> items, BigDecimal total, String status,
        OffsetDateTime createdAt, LocalDate issueDate, LocalDate dueDate, OffsetDateTime cancelledAt) {

    static InvoiceResponse from(Invoice invoice, LocalDate today) {
        var items = Map.copyOf(invoice.getItems());
        var total = items.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var cancelled = invoice.getCancelledAtUtc();
        return new InvoiceResponse(invoice.getInvoiceId(), invoice.getInvoiceNumber(), invoice.getRequestId(),
                invoice.getReportId(), invoice.getCompanyName(), invoice.getGstNumber(), invoice.getCustomerName(),
                invoice.getServiceAddress(), invoice.getCurrency(), items, total, invoice.status(today),
                invoice.getCreatedAtUtc().atOffset(ZoneOffset.UTC), invoice.getIssueDate(), invoice.getDueDate(),
                cancelled == null ? null : cancelled.atOffset(ZoneOffset.UTC));
    }
}
