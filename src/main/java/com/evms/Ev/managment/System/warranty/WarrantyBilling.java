package com.evms.Ev.managment.System.warranty;

import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import static com.evms.Ev.managment.System.warranty.WarrantySales.*;

@Component
class WarrantyBilling {
    private final JdbcClient db;
    private final int commission;
    WarrantyBilling(JdbcClient db,@Value("${EVMS_WARRANTY_COMMISSION_BPS:200}") int commission) {
        if (commission<0 || commission>10000) throw new IllegalArgumentException("Invalid warranty commission");
        this.db=db;
        this.commission=commission;
    }

    void create(Request r,String purpose,long amount,LocalDate due) {
        issue(r.id(),r.assetId(),r.companyId(),r.customerId(),purpose,amount,due,false);
    }

    void issue(long id,long asset,long company,long customer,String purpose,long amount,LocalDate due,boolean claim) {
        String number = claim ? switch (purpose) {
            case "CLAIM_INSPECTION" -> "CI-" + id;
            case "CLAIM_REPAIR" -> "CR-" + id;
            case "CLAIM_REPLACEMENT" -> "CX-" + id;
            default -> throw new IllegalArgumentException("Unknown claim purpose");
        } : "W-" + purpose + "-" + id;
        check(db.sql("""
            INSERT INTO invoices(request_id,report_id,company_id,customer_id,company_name,gst_number,customer_name,
              service_address,currency,draft_key,created_at_utc,invoice_number,issue_date,due_date,
              purpose,warranty_request_id,claim_id,commission_bps)
            SELECT a.request_id,a.report_id,c.company_id,u.customer_id,c.company_name,c.gst_number,
              CONCAT_WS(' ',u.first_name,u.last_name),CONCAT_WS(', ',s.installation_address,s.city,s.state,s.country,s.postal_code),
              'INR',UUID(),UTC_TIMESTAMP(6),?,UTC_DATE(),?,?,?,?,?
            FROM installed_chargers a JOIN installation_requests s USING(request_id)
              JOIN ev_companies c ON c.company_id=s.company_id JOIN customers u ON u.customer_id=s.customer_id
            WHERE a.asset_id=? AND c.company_id=? AND u.customer_id=?
            """).params(number,
                due,purpose,claim?null:id,claim?id:null,commission,asset,company,customer).update()==1);
        db.sql("INSERT INTO invoice_items(invoice_id,category,amount) VALUES(LAST_INSERT_ID(),?,?/100.00)")
                .params(purpose,amount).update();
    }

    List<Map<String,Object>> invoices(long id) {
        return db.sql("""
            SELECT i.invoice_id,i.purpose,i.due_date,i.collection_closed,x.amount,t.captured_paise,t.refunded_paise
            FROM invoices i JOIN invoice_items x USING(invoice_id) LEFT JOIN invoice_payment_totals t USING(invoice_id)
            WHERE i.warranty_request_id=? ORDER BY i.invoice_id
            """).param(id).query().listOfRows();
    }

    record Charge(String purpose,long captured,long refunded,boolean pending,boolean closed) {
        boolean full(long amount) { return captured==amount && refunded==0 && !pending; }
    }
    private static final String CHARGE="""
        SELECT i.purpose,COALESCE(t.captured_paise,0) AS captured,COALESCE(t.refunded_paise,0) AS refunded,
        EXISTS(SELECT 1 FROM payment_orders o JOIN payments p USING(gateway_order_id) JOIN refunds f USING(payment_id)
          WHERE o.invoice_id=i.invoice_id AND f.state IN ('REQUESTED','PENDING')) AS pending,
        i.collection_closed AS closed
        FROM invoices i LEFT JOIN invoice_payment_totals t USING(invoice_id) WHERE i.warranty_request_id=?
        """;

    boolean inspected(long id) {
        return db.sql(CHARGE+" AND i.purpose='INSPECTION'").param(id).query(Charge.class).optional()
                .map(c->c.full(30000)).orElse(false);
    }

    Charge charge(long id) {
        db.sql("SELECT invoice_id FROM invoices WHERE warranty_request_id=? ORDER BY invoice_id FOR UPDATE")
                .param(id).query(Long.class).list();
        var charge=db.sql(CHARGE+" ORDER BY i.invoice_id DESC LIMIT 1").param(id).query(Charge.class).optional();
        if (charge.isPresent() && charge.get().captured>0 && !charge.get().closed) close(id);
        return charge.orElse(null);
    }

    void closeUnpaid(long id) {
        db.sql("SELECT invoice_id FROM invoices WHERE warranty_request_id=? FOR UPDATE").param(id).query(Long.class).list();
        check(db.sql("""
            SELECT COUNT(*) FROM invoices i JOIN payment_orders o USING(invoice_id)
            WHERE i.warranty_request_id=? AND NOT i.collection_closed AND o.state<>'REJECTED'
            """).param(id).query(Long.class).single()==0);
        close(id);
    }
    void close(long id) {
        db.sql("UPDATE invoices SET collection_closed=TRUE WHERE warranty_request_id=?").param(id).update();
    }
}
