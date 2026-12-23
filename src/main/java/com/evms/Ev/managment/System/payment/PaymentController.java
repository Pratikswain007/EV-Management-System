package com.evms.Ev.managment.System.payment;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PaymentController {
    private static final String INVOICE = "/api/customers/invoices/{invoiceId}/payments";
    private static final String PAYMENT = "/api/customers/payments/{paymentId}";
    private static final String KEY = "[A-Za-z0-9._~-]{1,128}";
    private static final String PAYMENT_ID = "pay_[a-zA-Z0-9]{1,55}";
    private final PaymentService service;
    private final PaymentHistory history;

    public record Verification(@NotBlank @Pattern(regexp = "[0-9a-f-]{36}") String receipt,
            @NotBlank @Pattern(regexp = PAYMENT_ID) String paymentId,
            @NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String signature) {}
    public record RefundRequest(@NotNull @Positive @Digits(integer = 11, fraction = 2) BigDecimal amount) {}

    @PostMapping(INVOICE + "/order")
    public PaymentService.Checkout order(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long invoiceId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key) {
        return service.checkout(account(jwt), invoiceId, key);
    }

    @PostMapping(INVOICE + "/verify")
    public PaymentHistory.Detail verify(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long invoiceId,
            @RequestBody @Valid Verification input) {
        return service.verify(account(jwt), invoiceId, input.receipt(), input.paymentId(), input.signature());
    }

    @GetMapping(INVOICE)
    public List<PaymentHistory.Detail> customerHistory(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long invoiceId) {
        return history.invoice(account(jwt), false, invoiceId);
    }

    @GetMapping(PAYMENT)
    public PaymentHistory.Detail detail(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = PAYMENT_ID) String paymentId) {
        return history.customerPayment(account(jwt), paymentId);
    }

    @GetMapping(PAYMENT + "/receipt")
    public ResponseEntity<byte[]> receipt(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = PAYMENT_ID) String paymentId) throws IOException {
        var detail = history.customerPayment(account(jwt), paymentId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"receipt-" + paymentId + ".pdf\"")
                .body(PaymentHistory.receipt(detail));
    }

    @GetMapping("/api/companies/invoices/{invoiceId}/payments")
    public List<PaymentHistory.Detail> companyHistory(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long invoiceId) {
        return history.invoice(account(jwt), true, invoiceId);
    }

    @PostMapping("/api/companies/payments/{paymentId}/refund")
    public PaymentLedger.RefundRow refund(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = PAYMENT_ID) String paymentId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key,
            @RequestBody @Valid RefundRequest input) {
        return service.refund(account(jwt), paymentId, input.amount().movePointRight(2).longValueExact(), key);
    }

    @PostMapping(value = "/api/payments/webhooks/razorpay", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> webhook(jakarta.servlet.http.HttpServletRequest request,
            @RequestHeader("X-Razorpay-Signature") String signature,
            @RequestHeader("X-Razorpay-Event-Id") @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9_-]{0,127}") String eventId) throws IOException {
        byte[] raw = request.getInputStream().readNBytes(262145);
        if (raw.length > 262144) {
            return ResponseEntity.status(413).build();
        }
        try {
            service.webhook(raw, signature, eventId);
        } catch (org.springframework.dao.TransientDataAccessException
                | org.springframework.transaction.TransactionTimedOutException ex) {
            return ResponseEntity.status(503).header(HttpHeaders.RETRY_AFTER, "30").build();
        }
        return ResponseEntity.ok().build();
    }

    private static long account(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
