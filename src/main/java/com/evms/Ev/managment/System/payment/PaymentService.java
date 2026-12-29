package com.evms.Ev.managment.System.payment;

import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.payment.PaymentLedger.OrderRow;
import com.evms.Ev.managment.System.payment.PaymentLedger.RefundRow;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class PaymentService {
    private final PaymentLedger ledger;
    private final PaymentGateway gateway;
    private final PaymentHistory history;
    private final Semaphore checkoutSlots = new Semaphore(8);

    record Checkout(String keyId, String receipt, long invoiceId, String orderId, long amountPaise,
            String currency, String state, java.util.Map<String,Object> checkoutOptions) {}

    // Standard Checkout decides eligibility, lender terms and available tenures.
    private static final java.util.Map<String,Object> EMI = java.util.Map.of("config", java.util.Map.of(
            "display", java.util.Map.of(
                "blocks", java.util.Map.of("installments", java.util.Map.of("name", "Pay by EMI",
                        "instruments", java.util.List.of(java.util.Map.of("method", "emi")))),
                "sequence", java.util.List.of("block.installments"),
                "preferences", java.util.Map.of("show_default_blocks", true))));

    Checkout checkout(long customer, long invoice, String key) {
        return withCapacity(() -> createOrder(customer, invoice, key));
    }

    private Checkout createOrder(long customer, long invoice, String key) {
        String publicKey = gateway.checkoutKey();
        String receipt = UUID.randomUUID().toString();
        OrderRow order = ledger.reserveOrder(customer, invoice, key, receipt);
        if (receipt.equals(order.receipt())) {
            try {
                order = ledger.openOrder(order, gateway.createOrder(receipt, order.amountPaise()));
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode() == HttpStatus.UNPROCESSABLE_ENTITY) {
                    ledger.rejectOrder(receipt);
                }
                throw ex;
            }
        }
        return new Checkout(publicKey, order.receipt(), invoice, order.gatewayOrderId(), order.amountPaise(),
                "INR", order.state(), ledger.emiAvailable(invoice) ? EMI : java.util.Map.of());
    }

    PaymentHistory.Detail verify(long customer, long invoice, String receipt, String paymentId, String signature) {
        return withCapacity(() -> {
            String order = history.checkoutOrder(customer, invoice, receipt);
            var verified = gateway.verifyCheckout(order, paymentId, signature);
            ledger.recordPayment(verified);
            return history.customerPayment(customer, verified.id());
        });
    }

    RefundRow refund(long company, String payment, long amount, String key) {
        return withCapacity(() -> requestRefund(company, payment, amount, key));
    }

    private RefundRow requestRefund(long company, String payment, long amount, String key) {
        gateway.checkoutKey();
        String receipt = UUID.randomUUID().toString();
        var reservation = ledger.reserveRefund(company, payment, amount, key, receipt);
        if (!receipt.equals(reservation.receipt())) {
            return reservation;
        }
        try {
            return submitRefund(reservation);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNPROCESSABLE_ENTITY) {
                ledger.rejectRefund(receipt);
            }
            throw ex;
        }
    }

    RefundRow submitRefund(RefundRow reservation) {
        var result = gateway.refund(reservation.paymentId(), reservation.receipt(), reservation.amountPaise());
        return ledger.recordRefund(result, reservation);
    }

    void webhook(byte[] body, String signature, String id) {
        ledger.acceptEvent(id, gateway.verifyEvent(body, signature));
    }

    // Reserve capacity before writing anything. A gateway outage must not exhaust servlet threads.
    private <T> T withCapacity(Supplier<T> action) {
        if (!checkoutSlots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Payments are busy. Retry later.");
        }
        try {
            return action.get();
        } finally {
            checkoutSlots.release();
        }
    }
}
