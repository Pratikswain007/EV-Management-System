package com.evms.Ev.managment.System.charger;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import jakarta.validation.constraints.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChargerRegistry {
    private final JdbcTemplate db;
    private final NotificationEvents events;

    public record Asset(long id, long requestId, long reportId, Long predecessorId, String manufacturer,
            String model, String serialNumber, Instant installedAt, String location, String status, long version) {}
    public record Change(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max=500) String reason,
            @NotBlank @Size(max=100) String manufacturer, @NotBlank @Size(max=100) String model,
            @NotBlank @Size(max=128) String serialNumber) {}
    public record Retirement(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max=500) String reason) {}
    public record History(String event, Instant at, String actor, String reason, String manufacturer,
                          String model, String serialNumber) {}
    private record Scope(String clause, long account) {}

    private static final String SELECT = """
            SELECT a.*, CONCAT_WS(', ',r.installation_address,r.city,r.state,r.postal_code,r.country) AS location
            FROM installed_chargers a JOIN installation_requests r ON r.request_id=a.request_id WHERE
            """;

    private Scope scope(Jwt jwt) {
        long id = jwt.<Number>getClaim("accountId").longValue();
        return switch (jwt.getClaimAsString("accountType")) {
            case "CUSTOMER" -> new Scope("r.customer_id=?", id);
            case "EV_COMPANY" -> new Scope("r.company_id=?", id);
            case "ADMIN" -> new Scope("1=?", 1);
            default -> throw new AccessDeniedException("Charger access denied");
        };
    }

    private Asset map(ResultSet rs, int row) throws SQLException {
        return new Asset(rs.getLong("asset_id"),rs.getLong("request_id"),rs.getLong("report_id"),
                rs.getObject("predecessor_id",Long.class),rs.getString("manufacturer"),rs.getString("model"),
                rs.getString("serial_number"),rs.getObject("installed_at_utc",LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getString("location"),rs.getString("status"),rs.getLong("version"));
    }

    public List<Asset> list(Jwt jwt, String serial, int page, int size) {
        if (page<0 || size<1 || size>100) throw new ResponseStatusException(BAD_REQUEST);
        var scope = scope(jwt);
        return db.query(SELECT + scope.clause + " AND (? IS NULL OR a.serial_number=TRIM(?))"
                + " ORDER BY a.asset_id DESC LIMIT ? OFFSET ?", this::map, scope.account,serial,serial,size,(long)page*size);
    }

    public Asset get(Jwt jwt, long id) {
        var scope = scope(jwt);
        return db.query(SELECT + scope.clause + " AND a.asset_id=?",this::map,scope.account,id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    public List<History> history(Jwt jwt, long id) {
        get(jwt,id);
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("accountType"));
        return db.query("SELECT * FROM charger_history WHERE asset_id=? ORDER BY entry_id",
                (rs,n) -> new History(rs.getString("event_type"),
                        rs.getObject("occurred_at_utc",LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        admin ? rs.getString("actor") : null, admin ? rs.getString("reason") : null,
                        admin ? rs.getString("manufacturer") : null, admin ? rs.getString("model") : null,
                        admin ? rs.getString("serial_number") : null),id);
    }

    @Transactional
    public long register(long request, String actor) {
        var existing = db.queryForList("SELECT asset_id FROM installed_chargers WHERE original_request=?",
                Long.class,request);
        if (!existing.isEmpty()) return existing.getFirst();
        try {
            int rows = db.update("""
                    INSERT INTO installed_chargers(request_id,report_id,manufacturer,model,serial_number,installed_at_utc)
                    SELECT r.request_id,c.report_id,TRIM(c.charger_brand),TRIM(c.charger_model),
                           TRIM(c.serial_number),r.completed_at_utc
                    FROM installation_requests r JOIN installation_completion_reports c USING(request_id)
                    WHERE r.request_id=? AND r.status='COMPLETED' AND r.completed_at_utc IS NOT NULL
                      AND c.confirmation_status='CONFIRMED' AND c.safety_check_passed AND c.charging_test_passed
                      AND c.report_version=(SELECT MAX(report_version) FROM installation_completion_reports WHERE request_id=?)
                    """,request,request);
            if (rows!=1) throw new ResponseStatusException(CONFLICT,"Completed installation and confirmed report required");
        } catch (DuplicateKeyException duplicate) {
            throw duplicateAsset();
        }
        return created(actor,null,"REGISTERED");
    }

    private ResponseStatusException duplicateAsset() {
        return new ResponseStatusException(CONFLICT,"Serial number or installation already registered");
    }

    private long created(String actor,String reason,String action) {
        long id = db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        record(id,actor,action,reason);
        db.query("""
                SELECT r.customer_id,r.company_id FROM installation_requests r
                JOIN installed_chargers a USING(request_id) WHERE a.asset_id=?
                """, rs -> {
            events.record("CUSTOMER:"+rs.getLong(1),"CHARGER_"+action,"CHARGER",id);
            events.record("EV_COMPANY:"+rs.getLong(2),"CHARGER_"+action,"CHARGER",id);
        },id);
        return id;
    }

    private void record(long id,String actor,String action,String reason) {
        db.update("""
                INSERT INTO charger_history(asset_id,event_type,actor,reason,manufacturer,model,serial_number)
                SELECT asset_id,?,?,?,manufacturer,model,serial_number FROM installed_chargers WHERE asset_id=?
                """,action,actor,reason,id);
    }

    private void check(int rows) {
        if (rows!=1) throw new ResponseStatusException(CONFLICT,"Refresh the charger and check its active status");
    }

    @Transactional
    public Asset correct(Jwt jwt,long id,Change input) {
        try {
            check(db.update("""
                    UPDATE installed_chargers SET manufacturer=?,model=?,serial_number=?,version=version+1
                    WHERE asset_id=? AND status='ACTIVE' AND version=?
                    """,input.manufacturer.strip(),input.model.strip(),input.serialNumber.strip(),id,input.version));
        } catch (DuplicateKeyException duplicate) {
            throw duplicateAsset();
        }
        record(id,jwt.getSubject(),"CORRECTED",input.reason);
        return get(jwt,id);
    }

    @Transactional
    public Asset replace(Jwt jwt,long id,Change input) {
        retire(jwt,id,input.version,input.reason,"REPLACED");
        try {
            check(db.update("""
                    INSERT INTO installed_chargers(request_id,report_id,predecessor_id,manufacturer,model,serial_number,installed_at_utc)
                    SELECT request_id,report_id,asset_id,?,?,?,UTC_TIMESTAMP(6)
                    FROM installed_chargers WHERE asset_id=?
                    """,input.manufacturer.strip(),input.model.strip(),input.serialNumber.strip(),id));
        } catch (DuplicateKeyException duplicate) {
            throw duplicateAsset();
        }
        return get(jwt,created(jwt.getSubject(),input.reason,"REPLACEMENT_REGISTERED"));
    }

    @Transactional
    public Asset decommission(Jwt jwt,long id,Retirement input) {
        retire(jwt,id,input.version,input.reason,"DECOMMISSIONED");
        return get(jwt,id);
    }

    private void retire(Jwt jwt,long id,long version,String reason,String status) {
        check(db.update("UPDATE installed_chargers SET status=?,version=version+1"
                + " WHERE asset_id=? AND status='ACTIVE' AND version=?",status,id,version));
        record(id,jwt.getSubject(),status,reason);
    }
}
