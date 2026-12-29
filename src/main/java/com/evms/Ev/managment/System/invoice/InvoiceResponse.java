package com.evms.Ev.managment.System.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import com.evms.Ev.managment.System.payment.PaymentBalances.Totals;

public record InvoiceResponse(long invoiceId, String invoiceNumber, long requestId, long reportId,
        String companyName, String gstNumber, String customerName, String serviceAddress,
        String currency, Map<String, BigDecimal> items, BigDecimal total, String status,
        OffsetDateTime createdAt, LocalDate issueDate, LocalDate dueDate, OffsetDateTime cancelledAt,
        String paymentStatus, BigDecimal amountPaid, BigDecimal amountRefunded, BigDecimal outstandingBalance) {

    static InvoiceResponse from(Invoice invoice, LocalDate today, Totals payments) {
        var items = Map.copyOf(invoice.getItems());
        var total = items.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        var cancelled = invoice.getCancelledAtUtc();
        boolean issued = invoice.getIssueDate() != null;
        var balance = issued && !invoice.isCollectionClosed() ? payments.outstanding(total) : BigDecimal.ZERO;
        return new InvoiceResponse(invoice.getInvoiceId(), invoice.getInvoiceNumber(), invoice.getRequestId(),
                invoice.getReportId(), invoice.getCompanyName(), invoice.getGstNumber(), invoice.getCustomerName(),
                invoice.getServiceAddress(), invoice.getCurrency(), items, total, invoice.status(today, balance),
                invoice.getCreatedAtUtc().atOffset(ZoneOffset.UTC), invoice.getIssueDate(), invoice.getDueDate(),
                cancelled == null ? null : cancelled.atOffset(ZoneOffset.UTC),
                issued ? payments.status(total) : null, payments.netPaid(), payments.refunded(), balance);
    }
}
