package com.evms.Ev.managment.System.payment;

import java.util.List;
import java.util.Optional;

interface PaymentGateway {
    record Order(String id, String receipt, long amount) {}
    record Attempt(String id, String orderId, long amount, String state, String method, String failureCode) {}
    record Refund(String id, String paymentId, String receipt, long amount, String state) {}
    record Event(String type, String hash, Attempt payment, Refund refund) {}

    boolean enabled();
    String checkoutKey();
    Order createOrder(String receipt, long amount);
    Optional<Order> findOrder(String receipt);
    List<Attempt> attempts(String orderId);
    Attempt verifyCheckout(String orderId, String paymentId, String signature);
    Refund refund(String paymentId, String receipt, long amount);
    Optional<Refund> findRefund(String paymentId, String receipt);
    Refund fetchRefund(String refundId);
    Event verifyEvent(byte[] raw, String signature);
}
