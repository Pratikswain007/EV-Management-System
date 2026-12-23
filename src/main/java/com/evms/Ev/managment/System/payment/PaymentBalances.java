package com.evms.Ev.managment.System.payment;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class PaymentBalances {
    private final NamedParameterJdbcTemplate jdbc;

    public record Totals(BigDecimal captured, BigDecimal refunded) {
        public static final Totals ZERO = new Totals(BigDecimal.ZERO, BigDecimal.ZERO);

        public BigDecimal netPaid() {
            return captured.subtract(refunded);
        }

        public BigDecimal outstanding(BigDecimal total) {
            return total.subtract(netPaid()).max(BigDecimal.ZERO);
        }

        public String status(BigDecimal total) {
            if (netPaid().signum() == 0 && total.signum() > 0) {
                return "UNPAID";
            }
            int comparison = netPaid().compareTo(total);
            if (comparison < 0) {
                return "PARTIALLY_PAID";
            }
            return comparison == 0 ? "PAID" : "OVERPAID";
        }
    }

    public Totals forInvoice(long id) {
        return forInvoices(java.util.List.of(id)).getOrDefault(id, Totals.ZERO);
    }

    public Map<Long, Totals> forInvoices(Collection<Long> ids) {
        Map<Long, Totals> totals = new HashMap<>();
        if (!ids.isEmpty()) {
            jdbc.query("""
                    SELECT invoice_id, captured_paise, refunded_paise
                    FROM invoice_payment_totals WHERE invoice_id IN (:ids)
                    """, Map.of("ids", ids), rs -> {
                totals.put(rs.getLong(1), new Totals(rs.getBigDecimal(2).movePointLeft(2),
                        rs.getBigDecimal(3).movePointLeft(2)));
            });
        }
        return totals;
    }
}
