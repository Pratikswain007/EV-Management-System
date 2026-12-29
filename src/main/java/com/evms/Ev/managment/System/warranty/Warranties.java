package com.evms.Ev.managment.System.warranty;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly=true)
public class Warranties {
    private final JdbcClient db;
    private final NotificationEvents events;

    public record Terms(@NotBlank @Size(max=120) String provider, @NotBlank @Size(max=120) String planName,
            @Min(1) @Max(600) int months, @NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal priceInr,
            @NotBlank @Size(max=2000) String coverage, @NotBlank @Size(max=2000) String exclusions) {}
    public record Plan(long planId,long companyId,String provider,String planName,int months,BigDecimal priceInr,
                       String coverage,String exclusions,boolean enabled,String family,boolean sellExtension,boolean sellRenewal) {}
    public record Issue(@Positive long assetId,@Positive long planId,@NotNull LocalDate startsOn) {}
    public enum Action { CORRECT, SUSPEND, RESUME, CANCEL }
    public record Edit(@NotNull Action action,@NotNull @PositiveOrZero Long version,
                       @NotBlank @Size(max=500) String reason, LocalDate startsOn) {}
    public record Warranty(long warrantyId,long assetId,long planId,String serialNumber,String provider,
            String planName,String coverage,String exclusions,LocalDate startsOn,LocalDate expiresOn,
            String coverageStatus,long version) {}
    public record Entry(String actor,String actionName,String reason,LocalDate startsOn,LocalDate expiresOn,
                        LocalDateTime occurredAt) {}
    private record Asset(long companyId,long customerId,LocalDate installed,String status) {}
    record Scope(String filter,long id) {}

    Scope scope(Jwt jwt) {
        long id = jwt.<Number>getClaim("accountId").longValue();
        return switch(jwt.getClaimAsString("accountType")) {
            case "CUSTOMER" -> new Scope("customer_id=?",id);
            case "EV_COMPANY" -> new Scope("company_id=?",id);
            case "ADMIN" -> new Scope("1=?",1);
            default -> throw new AccessDeniedException("Invalid role");
        };
    }

    private ResponseStatusException missing() { return new ResponseStatusException(NOT_FOUND); }
    private ResponseStatusException conflict() { return new ResponseStatusException(CONFLICT,"Check coverage, asset status and version"); }
    private long inserted() { return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single(); }

    @Transactional
    public Plan create(Jwt jwt,Terms t) {
        try {
            db.sql("""
                    INSERT INTO warranty_plans(company_id,provider,plan_name,months,price_inr,coverage,exclusions)
                    VALUES(?,?,?,?,?,?,?)
                    """).params(scope(jwt).id,t.provider.strip(),t.planName.strip(),t.months,t.priceInr,
                    t.coverage,t.exclusions).update();
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT,"Plan name already used for this provider");
        }
        return plan(inserted());
    }

    private Plan plan(long id) {
        return db.sql("SELECT * FROM warranty_plans WHERE plan_id=? FOR UPDATE").param(id)
                .query(Plan.class).optional().orElseThrow(this::missing);
    }

    @Transactional
    public void retire(Jwt jwt,long id) {
        if (plan(id).companyId!=scope(jwt).id) throw missing();
        db.sql("UPDATE warranty_plans SET enabled=false WHERE plan_id=?").param(id).update();
    }

    public List<Plan> plans(Jwt jwt,int page,int size) {
        var s=scope(jwt);
        return db.sql("SELECT * FROM warranty_plans WHERE "+s.filter+" ORDER BY plan_id DESC LIMIT ? OFFSET ?")
                .params(s.id,size,(long)page*size).query(Plan.class).list();
    }

    public List<Warranty> list(Jwt jwt,int page,int size) {
        var s=scope(jwt);
        return db.sql("SELECT * FROM warranty_details WHERE "+s.filter+" ORDER BY warranty_id DESC LIMIT ? OFFSET ?")
                .params(s.id,size,(long)page*size).query(Warranty.class).list();
    }

    public Warranty get(Jwt jwt,long id) {
        var s=scope(jwt);
        return db.sql("SELECT * FROM warranty_details WHERE "+s.filter+" AND warranty_id=?")
                .params(s.id,id).query(Warranty.class).optional().orElseThrow(this::missing);
    }

    public List<Entry> history(long id) {
        return db.sql("SELECT * FROM warranty_history WHERE warranty_id=? ORDER BY entry_id")
                .param(id).query(Entry.class).list();
    }

    private Asset lock(long asset) {
        return db.sql("""
                SELECT r.company_id,r.customer_id,DATE(a.installed_at_utc) AS installed,a.status
                FROM installed_chargers a JOIN installation_requests r USING(request_id)
                WHERE a.asset_id=? FOR UPDATE
                """).param(asset).query(Asset.class).optional().orElseThrow(this::missing);
    }

    private LocalDate validate(Asset asset,Issue input,Plan p,long except) {
        if (asset.companyId!=p.companyId) throw missing();
        if (!asset.status.equals("ACTIVE") || input.startsOn.isBefore(asset.installed)
                || input.startsOn.getYear()>9948) throw conflict();
        LocalDate end=input.startsOn.plusMonths(p.months).minusDays(1);
        if (!db.sql("""
                SELECT warranty_id FROM charger_warranties JOIN warranty_plans p USING(plan_id)
                WHERE asset_id=? AND p.family=(SELECT family FROM warranty_plans WHERE plan_id=?) AND warranty_id<>?
                AND state<>'CANCELLED' AND starts_on<=? AND expires_on>=? FOR UPDATE
                """).params(input.assetId,p.planId,except,end,input.startsOn).query(Long.class).list().isEmpty())
            throw conflict();
        return end;
    }

    @Transactional
    public Warranty issue(Jwt jwt,Issue input) {
        Asset asset=lock(input.assetId);
        if ("EV_COMPANY".equals(jwt.getClaimAsString("accountType")) && asset.companyId!=scope(jwt).id) throw missing();
        Plan p=plan(input.planId);
        if (!p.enabled || db.sql("SELECT sell_extension OR sell_renewal OR EXISTS(SELECT 1 FROM warranty_requests r WHERE r.plan_id=p.plan_id) FROM warranty_plans p WHERE plan_id=?")
                .param(p.planId).query(Boolean.class).single()) throw conflict();
        LocalDate end=validate(asset,input,p,0);
        db.sql("INSERT INTO charger_warranties(asset_id,plan_id,starts_on,expires_on,next_notice) VALUES(?,?,?,?,?)")
                .params(input.assetId,input.planId,input.startsOn,end,end.minusDays(30)).update();
        long id=inserted();
        audit(id,jwt.getSubject(),"REGISTERED",null);
        events.record("CUSTOMER:"+asset.customerId,"WARRANTY_REGISTERED","WARRANTY",id);
        return get(jwt,id);
    }

    void audit(long id,String actor,String action,String reason) {
        db.sql("""
                INSERT INTO warranty_history(warranty_id,actor,action_name,reason,starts_on,expires_on)
                SELECT warranty_id,?,?,?,starts_on,expires_on FROM charger_warranties WHERE warranty_id=?
                """).params(actor,action,reason,id).update();
    }

    @Transactional
    public Warranty edit(Jwt jwt,long id,Edit change) {
        Warranty w=get(jwt,id);
        Asset asset=lock(w.assetId);
        String state=db.sql("SELECT state FROM charger_warranties WHERE warranty_id=? FOR UPDATE")
                .param(id).query(String.class).single();
        if (state.equals("CANCELLED") || w.version!=change.version) throw conflict();
        LocalDate start=w.startsOn, end=w.expiresOn;
        switch(change.action) {
            case CORRECT -> {
                if (db.sql("SELECT COUNT(*) FROM warranty_requests WHERE successor_id=? OR (original_id=? AND open_family IS NOT NULL)")
                        .params(id,id).query(Long.class).single()>0) throw conflict();
                if (change.startsOn==null || change.startsOn.equals(start)) throw new ResponseStatusException(BAD_REQUEST);
                start=change.startsOn;
                end=validate(asset,new Issue(w.assetId,w.planId,start),plan(w.planId),id);
            }
            case SUSPEND -> {
                if (!state.equals("VALID")) throw conflict();
                state="SUSPENDED";
            }
            case RESUME -> {
                if (!state.equals("SUSPENDED") || !asset.status.equals("ACTIVE")) throw conflict();
                state="VALID";
            }
            case CANCEL -> state="CANCELLED";
        }
        if (db.sql("""
                UPDATE charger_warranties SET starts_on=?,expires_on=?,state=?,version=version+1,
                    next_notice=IF(?, ?, next_notice) WHERE warranty_id=? AND version=?
                """).params(start,end,state,change.action==Action.CORRECT,end.minusDays(30),id,change.version).update()!=1)
            throw conflict();
        audit(id,jwt.getSubject(),change.action.name(),change.reason);
        events.record("CUSTOMER:"+asset.customerId,"WARRANTY_"+change.action,"WARRANTY",id);
        return get(jwt,id);
    }
}
