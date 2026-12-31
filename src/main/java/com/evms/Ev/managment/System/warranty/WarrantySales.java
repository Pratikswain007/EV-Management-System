package com.evms.Ev.managment.System.warranty;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation=Isolation.READ_COMMITTED)
public class WarrantySales {
    private final JdbcClient db;
    private final Warranties warranties;
    private final NotificationEvents events;
    private final WarrantyBilling billing;
    private final com.evms.Ev.managment.System.technician.TechnicianJobs jobs;
    private static final String REVIEW_FILTER="""
        AND (status='PAYMENT_REVIEW' OR EXISTS (
          SELECT 1 FROM warranty_request_history h WHERE h.warranty_request_id=warranty_requests.id
          AND h.status='REVIEW_REQUIRED' AND NOT EXISTS (
            SELECT 1 FROM warranty_request_history resolved WHERE resolved.warranty_request_id=h.warranty_request_id
            AND resolved.entry_id>h.entry_id AND resolved.status='REFUNDED')))
        """;

    record Policy(@Min(1) @Max(3650) int extensionDays,@Min(1) @Max(3650) int renewalDays,
                  @Min(1) @Max(100) int maxYears,boolean inspectExtension,boolean inspectRenewal,
                  @Min(1) @Max(365) int approvalDays,@Min(1) @Max(365) int inspectionDays) {}
    record Options(@NotNull @Pattern(regexp="[A-Z0-9_]{1,40}") String family,
                   boolean sellExtension,boolean sellRenewal) {}
    record Apply(@Positive long planId,@NotNull @Pattern(regexp="[a-zA-Z0-9._~-]{1,100}") String requestKey) {}
    record Change(@NotNull @PositiveOrZero Long version,@Size(max=500) String reason,
                  LocalDateTime scheduledAt,Boolean passed,@Positive Long technicianId,LocalDateTime serviceEndsAt) {}
    record Window(long warrantyId,long assetId,long companyId,long customerId,String family,LocalDate expiresOn,
                  String kind,boolean inspection,int approvalDays,int inspectionDays,LocalDate cutoff,String eligibility) {}
    record Request(long id,long originalId,long planId,long assetId,long companyId,long customerId,String family,
                   String kind,String status,boolean inspectionRequired,LocalDateTime scheduledAt,LocalDate passedOn,
                   LocalDate dueOn,long pricePaise,int months,String coverage,String exclusions,Long successorId,
                   long version,LocalDateTime createdAt) {
        boolean is(String... states) { return Arrays.asList(states).contains(status); }
    }
    record Detail(Request request,List<Map<String,Object>> invoices,long inspectionFeePaise) {}

    static void check(boolean valid) {
        if (!valid) throw new ResponseStatusException(CONFLICT,"Refresh request, eligibility and payment status");
    }
    private ResponseStatusException missing() { return new ResponseStatusException(NOT_FOUND); }
    private long account(Jwt jwt) { return warranties.scope(jwt).id(); }
    static LocalDate today() { return LocalDate.now(ZoneOffset.UTC); }

    Policy policy(Jwt jwt) {
        return db.sql("SELECT * FROM warranty_policies WHERE company_id=?").param(account(jwt))
                .query(Policy.class).optional().orElse(new Policy(90,180,10,false,true,7,30));
    }
    void policy(Jwt jwt,Policy p) {
        db.sql("""
            INSERT INTO warranty_policies VALUES(?,?,?,?,?,?,?,?) AS incoming
            ON DUPLICATE KEY UPDATE extension_days=incoming.extension_days,renewal_days=incoming.renewal_days,
              max_years=incoming.max_years,inspect_extension=incoming.inspect_extension,
              inspect_renewal=incoming.inspect_renewal,approval_days=incoming.approval_days,inspection_days=incoming.inspection_days
            """).params(account(jwt),p.extensionDays,p.renewalDays,p.maxYears,p.inspectExtension,p.inspectRenewal,
                p.approvalDays,p.inspectionDays).update();
    }
    void options(Jwt jwt,long plan,Options o) {
        var current=db.sql("SELECT family FROM warranty_plans WHERE plan_id=? AND company_id=? AND enabled FOR UPDATE")
                .params(plan,account(jwt)).query(String.class).optional().orElseThrow(this::missing);
        if (!current.equals(o.family)) {
            check(db.sql("""
                SELECT COUNT(*) FROM warranty_plans WHERE plan_id=? AND NOT configured
                  AND NOT EXISTS(SELECT 1 FROM charger_warranties WHERE plan_id=?)
                """).params(plan,plan).query(Integer.class).single()==1);
        }
        check(db.sql("""
            UPDATE warranty_plans SET family=?,sell_extension=?,sell_renewal=?,configured=TRUE
            WHERE plan_id=? AND (price_inr>0 OR ?=FALSE)
            """).params(o.family,o.sellExtension,o.sellRenewal,plan,o.sellExtension||o.sellRenewal).update()==1);
    }

    private Window window(long id) {
        return db.sql("SELECT * FROM warranty_windows WHERE warranty_id=?").param(id).query(Window.class)
                .optional().orElseThrow(this::missing);
    }
    Window eligibility(Jwt jwt,long id) {
        warranties.get(jwt,id);
        Window w=window(id);
        if (db.sql("SELECT COUNT(*) FROM warranty_requests WHERE asset_id=? AND open_family=?")
                .params(w.assetId,w.family).query(Integer.class).single()>0)
            return new Window(id,w.assetId,w.companyId,w.customerId,w.family,w.expiresOn,w.kind,w.inspection,
                    w.approvalDays,w.inspectionDays,w.cutoff,"REQUEST_OPEN");
        return w;
    }
    List<Warranties.Plan> plans(Jwt jwt,long id) {
        Window w=eligibility(jwt,id);
        return w.eligibility.equals("ELIGIBLE") ? offers(w) : List.of();
    }
    private List<Warranties.Plan> offers(Window w) {
        return db.sql("""
            SELECT * FROM warranty_plans WHERE company_id=? AND family=? AND enabled AND price_inr>0
              AND IF(?='EXTENSION',sell_extension,sell_renewal) ORDER BY plan_id
            """).params(w.companyId,w.family,w.kind).query(Warranties.Plan.class).list();
    }
    List<Warranties.Warranty> coverage(Jwt jwt,long id) {
        var w=warranties.get(jwt,id);
        return db.sql("""
            SELECT d.* FROM warranty_details d JOIN warranty_plans p USING(plan_id)
            WHERE d.asset_id=? AND p.family=(SELECT family FROM warranty_plans WHERE plan_id=?) ORDER BY starts_on
            """).params(w.assetId(),w.planId()).query(Warranties.Warranty.class).list();
    }
    private void lockAsset(long id) {
        db.sql("SELECT asset_id FROM installed_chargers WHERE asset_id=? FOR UPDATE").param(id).query(Long.class).single();
    }
    Detail apply(Jwt jwt,long id,Apply input,String kind) {
        lockAsset(warranties.get(jwt,id).assetId());
        var prior=db.sql("SELECT * FROM warranty_requests WHERE customer_id=? AND request_key=?")
                .params(account(jwt),input.requestKey).query(Request.class).optional();
        if (prior.isPresent()) {
            var r=prior.get();
            check(r.originalId==id && r.planId==input.planId && r.kind.equals(kind));
            return detail(jwt,r.id);
        }
        Window w=eligibility(jwt,id);
        check(w.kind.equals(kind) && w.eligibility.equals("ELIGIBLE"));
        db.sql("SELECT plan_id FROM warranty_plans WHERE plan_id=? AND company_id=? FOR UPDATE")
                .params(input.planId,w.companyId).query(Long.class).optional().orElseThrow(this::missing);
        var plan=offers(w).stream().filter(p->p.planId()==input.planId).findFirst().orElseThrow(this::missing);
        try {
            db.sql("""
                INSERT INTO warranty_requests(original_id,asset_id,company_id,customer_id,plan_id,family,kind,status,
                  request_key,inspection_required,price_paise,months,coverage,exclusions,due_on)
                VALUES(?,?,?,?,?,?,?,'SUBMITTED',?,?,?,?,?,?,?)
                """).params(id,w.assetId,w.companyId,w.customerId,input.planId,w.family,kind,input.requestKey,
                    w.inspection,plan.priceInr().movePointRight(2).longValueExact(),plan.months(),plan.coverage(),
                    plan.exclusions(),w.cutoff).update();
        } catch (DuplicateKeyException e) { throw new ResponseStatusException(CONFLICT); }
        long key=db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        log(lock(key),jwt.getSubject(),"SUBMITTED",null);
        return detail(jwt,key);
    }

    Request lock(long id) {
        return db.sql("SELECT * FROM warranty_requests WHERE id=? FOR UPDATE").param(id)
                .query(Request.class).optional().orElseThrow(this::missing);
    }
    private Request scoped(Jwt jwt,long id) {
        var s=warranties.scope(jwt);
        return db.sql("SELECT * FROM warranty_requests WHERE id=? AND "+s.filter()).params(id,s.id())
                .query(Request.class).optional().orElseThrow(this::missing);
    }
    Detail detail(Jwt jwt,long id) {
        return new Detail(scoped(jwt,id),billing.invoices(id),30000);
    }
    List<Request> list(Jwt jwt,int page,int size,boolean review) {
        var s=warranties.scope(jwt);
        return db.sql("SELECT * FROM warranty_requests WHERE "+s.filter()+
                (review?REVIEW_FILTER:"")+" ORDER BY id DESC LIMIT ? OFFSET ?")
                .params(s.id(),size,(long)size*page).query(Request.class).list();
    }
    List<Map<String,Object>> history(Jwt jwt,long id) {
        scoped(jwt,id);
        String actor="CUSTOMER".equals(jwt.getClaimAsString("accountType"))?"":"actor,";
        return db.sql("SELECT "+actor+"status,reason,occurred_at FROM warranty_request_history WHERE warranty_request_id=? ORDER BY entry_id")
                .param(id).query().listOfRows();
    }
    private void log(Request r,String actor,String state,String reason) {
        db.sql("INSERT INTO warranty_request_history(warranty_request_id,actor,status,reason) VALUES(?,?,?,?)")
                .params(r.id,actor,state,reason).update();
        for (String recipient:List.of("CUSTOMER:"+r.customerId,"EV_COMPANY:"+r.companyId))
            events.record(recipient,"WARRANTY_"+state,"WARRANTY_REQUEST",r.id);
        if (state.equals("PAYMENT_REVIEW") || state.equals("REVIEW_REQUIRED"))
            db.sql("SELECT admin_id FROM admins WHERE status='ACTIVE'").query(Long.class).list()
                .forEach(id->events.record("ADMIN:"+id,"WARRANTY_PAYMENT_REVIEW","WARRANTY_REQUEST",r.id));
    }
    void move(Request r,String actor,String state,String reason) {
        if (r.is("INSPECTION_SCHEDULED") && !state.equals("INSPECTION_SCHEDULED"))
            jobs.finish("RENEWAL_INSPECTION",r.id,state.startsWith("INSPECTION_")?"COMPLETED":"CANCELLED");
        db.sql("UPDATE warranty_requests SET status=?,version=version+1 WHERE id=?").params(state,r.id).update();
        log(r,actor,state,reason);
    }
    private Window validate(Request r) {
        lockAsset(r.assetId);
        db.sql("SELECT plan_id FROM warranty_plans WHERE plan_id=? FOR UPDATE").param(r.planId).query(Long.class).single();
        db.sql("SELECT company_id FROM ev_companies WHERE company_id=? FOR UPDATE").param(r.companyId).query(Long.class).single();
        db.sql("SELECT company_id FROM warranty_policies WHERE company_id=? FOR UPDATE").param(r.companyId).query(Long.class).optional();
        Window w=window(r.originalId);
        check(w.eligibility.equals("ELIGIBLE") && w.kind.equals(r.kind) && w.companyId==r.companyId
            && w.customerId==r.customerId && !today().isAfter(r.dueOn)
            && offers(w).stream().anyMatch(p->p.planId()==r.planId));
        return w;
    }
    private void inspected(Request r,Window w) {
        if (w.inspection || r.inspectionRequired)
            check(r.passedOn!=null && today().isBefore(r.passedOn.plusDays(w.inspectionDays)) && billing.inspected(r.id));
    }
    public void checkout(long requestId,String purpose) {
        Request r=lock(requestId);
        Window w=validate(r);
        if (purpose.equals("INSPECTION")) check(r.is("INSPECTION_REQUIRED"));
        else {
            check(r.is("PAYMENT_PENDING") && r.kind.equals(purpose));
            inspected(r,w);
        }
    }

    Detail change(Jwt jwt,long id,String action,Change c) {
        scoped(jwt,id);
        Request r=lock(id);
        check(r.version==c.version);
        String actor=jwt.getSubject();
        if (action.equals("cancel") || action.equals("reject")) {
            check(r.is("SUBMITTED","UNDER_REVIEW","INSPECTION_REQUIRED","INSPECTION_PASSED","PAYMENT_PENDING"));
            if (action.equals("reject")) check(c.reason!=null && !c.reason.isBlank());
            billing.closeUnpaid(id);
            move(r,actor,action.equals("reject")?"REJECTED":"CANCELLED",c.reason);
            return detail(jwt,id);
        }
        Window w=validate(r);
        switch(action) {
            case "review" -> {
                check(r.is("SUBMITTED"));
                move(r,actor,"UNDER_REVIEW",c.reason);
            }
            case "inspection" -> {
                if (r.is("UNDER_REVIEW")) {
                    check(c.scheduledAt==null && c.technicianId==null && c.serviceEndsAt==null);
                    db.sql("UPDATE warranty_requests SET inspection_required=TRUE WHERE id=?").param(id).update();
                    billing.create(r,"INSPECTION",30000,r.dueOn);
                    move(r,actor,"INSPECTION_REQUIRED",c.reason);
                } else {
                    check((r.is("INSPECTION_PAID") || r.is("INSPECTION_SCHEDULED") && c.technicianId!=null)
                        && billing.inspected(id) && c.scheduledAt!=null
                        && c.scheduledAt.isAfter(LocalDateTime.now(ZoneOffset.UTC)) && !c.scheduledAt.toLocalDate().isAfter(w.cutoff));
                    if (c.technicianId!=null || c.serviceEndsAt!=null) {
                        check(c.technicianId!=null && c.serviceEndsAt!=null);
                        jobs.requirePortal(r.companyId,c.technicianId);
                        jobs.offer(r.companyId,c.technicianId,"RENEWAL_INSPECTION",id,c.scheduledAt,c.serviceEndsAt);
                    }
                    db.sql("UPDATE warranty_requests SET scheduled_at=? WHERE id=?").params(c.scheduledAt,id).update();
                    move(r,actor,"INSPECTION_SCHEDULED",c.scheduledAt.toString());
                }
            }
            case "result" -> {
                check(r.is("INSPECTION_SCHEDULED") && billing.inspected(id) && c.passed!=null
                    && !r.scheduledAt.isAfter(LocalDateTime.now(ZoneOffset.UTC)) && c.reason!=null && !c.reason.isBlank());
                jobs.start("RENEWAL_INSPECTION",id);
                if (c.passed) db.sql("""
                    UPDATE warranty_requests SET passed_on=UTC_DATE(),due_on=LEAST(due_on,?),warned=FALSE WHERE id=?
                    """).params(today().plusDays(w.inspectionDays-1),id).update();
                move(r,actor,c.passed?"INSPECTION_PASSED":"INSPECTION_FAILED",c.reason);
            }
            case "approve" -> {
                check(r.is("UNDER_REVIEW","INSPECTION_PASSED"));
                inspected(r,w);
                LocalDate due=Collections.min(List.of(w.cutoff,r.dueOn,today().plusDays(w.approvalDays-1)));
                db.sql("UPDATE warranty_requests SET due_on=?,warned=FALSE WHERE id=?").params(due,id).update();
                log(r,actor,"APPROVED",c.reason);
                billing.create(r,r.kind,r.pricePaise,due);
                move(r,actor,"PAYMENT_PENDING",null);
            }
            default -> throw missing();
        }
        return detail(jwt,id);
    }

    private void issue(Request r,Window w) {
        inspected(r,w);
        LocalDate start=r.kind.equals("RENEWAL")?today():w.expiresOn.plusDays(1);
        LocalDate end=start.plusMonths(r.months).minusDays(1);
        check(end.getYear()<=9999);
        check(db.sql("""
            SELECT COUNT(*) FROM charger_warranties c JOIN warranty_plans p USING(plan_id)
            WHERE asset_id=? AND family=? AND state<>'CANCELLED' AND starts_on<=? AND expires_on>=?
            """).params(r.assetId,r.family,end,start).query(Integer.class).single()==0);
        db.sql("INSERT INTO charger_warranties(asset_id,plan_id,starts_on,expires_on,next_notice) VALUES(?,?,?,?,?)")
                .params(r.assetId,r.planId,start,end,end.minusDays(30)).update();
        long successor=db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        warranties.audit(successor,"SYSTEM",r.kind,"Verified request "+r.id);
        db.sql("UPDATE warranty_requests SET successor_id=? WHERE id=?").params(successor,r.id).update();
        log(r,"SYSTEM","PAID",null);
        move(r,"SYSTEM","ISSUED",null);
    }

    void retry(Jwt jwt,long id,Change c) {
        Request r=lock(id);
        check(r.version==c.version && r.is("PAYMENT_REVIEW") && r.successorId==null);
        log(r,jwt.getSubject(),"RETRY",c.reason);
        settle(id,true);
    }

    // Closed requests must never reclaim the unique open slot from a newer purchase.
    private void review(Request r,String reason) {
        if (r.is("ISSUED","EXPIRED","INSPECTION_FAILED","REJECTED","CANCELLED")) {
            if (db.sql("SELECT COUNT(*) FROM warranty_request_history WHERE warranty_request_id=? AND status='REVIEW_REQUIRED'")
                    .param(r.id).query(Long.class).single()==0) log(r,"SYSTEM","REVIEW_REQUIRED",reason);
        } else move(r,"SYSTEM","PAYMENT_REVIEW",reason);
    }

    void settle(long id,boolean retry) {
        Request r=lock(id);
        var charge=billing.charge(id);
        if (charge!=null && charge.captured()>0) {
            boolean inspection=charge.purpose().equals("INSPECTION");
            if (charge.refunded()==charge.captured()) {
                if (r.successorId!=null && !inspection) {
                    lockAsset(r.assetId);
                    if (db.sql("""
                        UPDATE charger_warranties SET state='CANCELLED',version=version+1
                        WHERE warranty_id=? AND state<>'CANCELLED'
                        """).param(r.successorId).update()==1)
                        warranties.audit(r.successorId,"SYSTEM","CANCEL","Full refund for request "+id);
                }
                if (!inspection && r.successorId!=null) {
                    long current=r.successorId;
                    while (true) {
                        var next=db.sql("SELECT successor_id FROM warranty_claim_transfers WHERE original_id=? FOR UPDATE")
                                .param(current).query(Long.class).optional();
                        if (next.isEmpty()) break;
                        current=next.get();
                        if (db.sql("UPDATE charger_warranties SET state='CANCELLED',version=version+1 WHERE warranty_id=? AND state<>'CANCELLED'")
                                .param(current).update()==1)
                            warranties.audit(current,"SYSTEM","CANCEL","Transferred coverage refund for request "+id);
                    }
                }
                if (!r.is("REFUNDED")) move(r,"SYSTEM","REFUNDED",null);
                return;
            }
            if (r.is("PAYMENT_REVIEW") && !retry) return;
            if (!charge.full(inspection?30000:r.pricePaise)) {
                if (retry) throw new ResponseStatusException(CONFLICT);
                review(r,"Check capture and refunds");
                return;
            }
            if (inspection && r.is("INSPECTION_PAID","INSPECTION_SCHEDULED","INSPECTION_PASSED",
                    "INSPECTION_FAILED","REJECTED","CANCELLED","EXPIRED") && db.sql("SELECT COUNT(*) FROM warranty_request_history WHERE warranty_request_id=? AND status='INSPECTION_PAID'")
                    .param(id).query(Long.class).single()>0) {
                // A completed inspection is independent of the coverage invoice.
            } else if (!inspection && r.successorId!=null) {
                return;
            } else {
                try {
                    check(retry || r.is(inspection?"INSPECTION_REQUIRED":"PAYMENT_PENDING"));
                    Window w=validate(r);
                    if (inspection) move(r,"SYSTEM","INSPECTION_PAID",null);
                    else issue(r,w);
                } catch (ResponseStatusException exception) {
                    if (retry) throw exception;
                    review(r,"Recheck coverage, dates and eligibility");
                }
                return;
            }
        }
        if (retry) throw new ResponseStatusException(CONFLICT);
        if (r.is("SUBMITTED","UNDER_REVIEW","INSPECTION_REQUIRED","INSPECTION_PAID","INSPECTION_SCHEDULED",
                "INSPECTION_PASSED","PAYMENT_PENDING")) {
            if (today().isAfter(r.dueOn)) {
                billing.close(id);
                move(r,"SYSTEM","EXPIRED",null);
            } else if (r.is("PAYMENT_PENDING") && !r.dueOn.isAfter(today().plusDays(1))
                    && db.sql("UPDATE warranty_requests SET warned=TRUE WHERE id=? AND NOT warned").param(id).update()==1)
                events.record("CUSTOMER:"+r.customerId,"WARRANTY_APPROVAL_EXPIRING","WARRANTY_REQUEST",id);
        }
    }
}
