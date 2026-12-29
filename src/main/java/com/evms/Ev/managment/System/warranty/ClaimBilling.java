package com.evms.Ev.managment.System.warranty;

import static com.evms.Ev.managment.System.warranty.Claims.*;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@RequiredArgsConstructor
class ClaimBilling {
    private final JdbcClient db;
    private final WarrantyBilling billing;

    record Charge(String purpose, long amount, long captured, long refunded, boolean pending) {
        boolean paid() {
            return captured == amount && refunded == 0 && !pending;
        }

        boolean inspection() {
            return purpose.equals("CLAIM_INSPECTION");
        }
    }

    void issue(Claim c, boolean inspection) {
        billing.issue(
                c.id(),
                c.assetId(),
                c.companyId(),
                c.customerId(),
                inspection
                        ? "CLAIM_INSPECTION"
                        : c.replacement() ? "CLAIM_REPLACEMENT" : "CLAIM_REPAIR",
                inspection ? 30000 : c.payable(),
                now().toLocalDate().plusDays(7),
                true);
    }

    List<Map<String, Object>> invoices(long id) {
        return db.sql(
                        "SELECT"
                            + " invoice_id,purpose,amount,captured,refunded,pending,collection_closed"
                            + " FROM claim_charges WHERE claim_id=?")
                .param(id)
                .query()
                .listOfRows();
    }

    List<Charge> lock(long id) {
        db.sql("SELECT invoice_id FROM invoices WHERE claim_id=? ORDER BY invoice_id FOR UPDATE")
                .param(id)
                .query(Long.class)
                .list();
        return db.sql("SELECT * FROM claim_charges WHERE claim_id=?")
                .param(id)
                .query(Charge.class)
                .list();
    }

    void close(long id) {
        db.sql("UPDATE invoices SET collection_closed=TRUE WHERE claim_id=?").param(id).update();
    }

    void gate(Claim c) {
        var charges = lock(c.id());
        require(
                c.payable() == 0
                        || c.accepted()
                                && charges.stream()
                                        .anyMatch(
                                                x ->
                                                        !x.inspection()
                                                                && x.amount == c.payable()
                                                                && x.paid()));
        for (var x : charges)
            require(
                    x.paid()
                            || x.inspection()
                                    && c.refundDue()
                                    && x.captured == x.amount
                                    && x.refunded == x.amount
                                    && !x.pending);
    }
}
