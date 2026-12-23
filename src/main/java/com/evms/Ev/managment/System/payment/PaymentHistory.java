package com.evms.Ev.managment.System.payment;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.librepdf.openpdf.fonts.Liberation;
import org.openpdf.text.Document;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class PaymentHistory {
    private final JdbcClient jdbc;

    record Refund(String receipt, String gatewayRefundId, String paymentId, long amountPaise, String state,
            LocalDateTime createdAt, LocalDateTime processedAt) {}
    record Payment(String paymentId, String gatewayOrderId, long invoiceId, String invoiceNumber,
            String companyName, String customerName, long amountPaise, String currency, String state,
            String method, String failureCode, LocalDateTime createdAt, LocalDateTime capturedAt) {}
    record Detail(Payment payment, String status, long refundedPaise, List<Refund> refunds) {}

    String checkoutOrder(long customer, long invoice, String receipt) {
        return jdbc.sql("""
                SELECT o.gateway_order_id FROM payment_orders o JOIN invoices i USING (invoice_id)
                WHERE o.invoice_id=? AND i.customer_id=? AND o.receipt=? AND o.gateway_order_id IS NOT NULL
                """).params(invoice, customer, receipt).query(String.class).optional()
                .orElseThrow(PaymentLedger::missing);
    }

    Detail customerPayment(long customer, String id) {
        return details(customer, false, null, id).stream().findFirst().orElseThrow(PaymentLedger::missing);
    }

    List<Detail> invoice(long account, boolean company, long invoice) {
        return details(account, company, invoice, null);
    }

    private List<Detail> details(long account, boolean company, Long invoice, String payment) {
        String owner = company ? "company_id" : "customer_id";
        if (invoice != null) {
            jdbc.sql("SELECT invoice_id FROM invoices WHERE invoice_id=? AND issue_date IS NOT NULL AND "
                    + owner + "=?").params(invoice, account).query(Long.class).optional()
                    .orElseThrow(PaymentLedger::missing);
        }
        String scope = """
                FROM payments p JOIN payment_orders o USING (gateway_order_id)
                JOIN invoices i ON i.invoice_id=o.invoice_id WHERE i.""" + owner + "=? AND "
                + (invoice != null ? "i.invoice_id=?" : "p.payment_id=?");
        Object target = invoice != null ? invoice : payment;
        var payments = jdbc.sql("""
                SELECT p.*, i.invoice_id, i.invoice_number, i.company_name, i.customer_name, o.currency
                """ + scope + " ORDER BY p.created_at DESC, p.payment_id").params(account, target)
                .query(Payment.class).list();
        var refunds = jdbc.sql("SELECT r.* FROM refunds r JOIN (SELECT p.payment_id " + scope
                + ") owned ON owned.payment_id=r.payment_id ORDER BY r.created_at DESC, r.receipt")
                .params(account, target).query(Refund.class).list().stream()
                .collect(Collectors.groupingBy(Refund::paymentId));
        return payments.stream().map(p -> detail(p, refunds.getOrDefault(p.paymentId(), List.of()))).toList();
    }

    private static Detail detail(Payment payment, List<Refund> refunds) {
        long refunded = refunds.stream().filter(r -> "PROCESSED".equals(r.state())).mapToLong(Refund::amountPaise).sum();
        String status = refunded == 0 ? payment.state()
                : refunded == payment.amountPaise() ? "REFUNDED" : "PARTIALLY_REFUNDED";
        return new Detail(payment, status, refunded, refunds);
    }

    static byte[] receipt(Detail detail) throws IOException {
        var payment = detail.payment();
        if (payment.capturedAt() == null) {
            throw PaymentLedger.conflict("A receipt requires a captured payment.");
        }
        var out = new ByteArrayOutputStream();
        var regular = Liberation.SANS.create(11);
        try (var document = new Document()) {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("Payment receipt   " + payment.invoiceNumber(), Liberation.SANS_BOLD.create(18)));
            document.add(new Paragraph("Installer   " + payment.companyName(), regular));
            document.add(new Paragraph("Customer   " + payment.customerName(), regular));
            document.add(new Paragraph("Razorpay payment   " + payment.paymentId(), regular));
            document.add(new Paragraph("Capture recorded   " + payment.capturedAt() + " UTC", regular));
            document.add(new Paragraph("Amount received   INR " + BigDecimal.valueOf(payment.amountPaise(), 2), regular));
            document.add(new Paragraph("Refunded   INR " + BigDecimal.valueOf(detail.refundedPaise(), 2), regular));
            document.add(new Paragraph("Net received   INR "
                    + BigDecimal.valueOf(payment.amountPaise() - detail.refundedPaise(), 2), Liberation.SANS_BOLD.create(13)));
            document.add(new Paragraph("Razorpay test mode. No real funds transferred.", regular));
        }
        return out.toByteArray();
    }
}
