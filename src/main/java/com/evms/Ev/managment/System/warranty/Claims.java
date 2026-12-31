package com.evms.Ev.managment.System.warranty;

import static org.springframework.http.HttpStatus.*;

import com.evms.Ev.managment.System.charger.ChargerRegistry;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationAccess;
import com.evms.Ev.managment.System.notification.NotificationEvents;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
class Claims {
    private final JdbcClient db;
    private final Warranties warranties;
    private final CompanyInstallationAccess access;
    private final NotificationEvents events;
    private final ClaimBilling billing;
    private final ChargerRegistry registry;
    private final com.evms.Ev.managment.System.technician.TechnicianJobs jobs;

    @Value("${evms.claim.window-days:30}")
    int window;

    @Value("${evms.claim.dispute-days:7}")
    int disputeDays;

    @Value("${evms.claim.response-hours:48}")
    int responseHours;

    @Value("${evms.claim.service-days:7}")
    int serviceDays;

    enum Category {
        CHARGER_HARDWARE_FAILURE,
        CHARGING_PERFORMANCE_ISSUE,
        ELECTRICAL_INSTALLATION_DEFECT,
        SAFETY_CONCERN,
        PHYSICAL_DAMAGE,
        WARRANTY_REPLACEMENT_REQUEST,
        WARRANTY_REPAIR_REQUEST,
        OTHER_COVERED_ISSUE
    }

    record Rule(
            @NotNull Category category,
            @NotNull @Pattern(regexp = "[A-Z0-9_]{1,64}") String component,
            @NotNull Boolean covered) {}

    void rule(Jwt jwt, long id, Rule rule) {
        long company = scope(jwt).id();
        db.sql(
                        "SELECT plan_id FROM warranty_plans WHERE plan_id=? AND company_id=? AND"
                                + " enabled FOR UPDATE")
                .params(id, company)
                .query(Long.class)
                .optional()
                .orElseThrow(Claims::missing);
        require(
                db.sql(
                                "SELECT NOT EXISTS(SELECT 1 FROM charger_warranties WHERE"
                                    + " plan_id=?) AND NOT EXISTS(SELECT 1 FROM warranty_requests"
                                    + " WHERE plan_id=?)")
                        .params(id, id)
                        .query(Boolean.class)
                        .single());
        try {
            db.sql(
                            "INSERT INTO"
                                + " warranty_plan_coverage_rules(plan_id,component,category,covered)"
                                + " VALUES(?,?,?,?)")
                    .params(id, rule.component, rule.category.name(), rule.covered)
                    .update();
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ResponseStatusException(CONFLICT);
        }
    }

    record Submission(
            @NotNull Category category,
            @NotNull @Pattern(regexp = "[A-Z0-9_]{1,64}") String component,
            @NotNull LocalDate incidentDate,
            @NotBlank @Size(max = 2000) String description,
            @Size(max = 1000) String usageDetails,
            @Size(max = 100) String errorCode,
            @NotNull @Pattern(regexp = "[a-zA-Z0-9_.:-]{1,100}") String requestKey) {}

    record Command(
            @NotNull Long version,
            @NotBlank @Size(max = 500) String reason,
            LocalDateTime scheduledAt,
            Boolean passed,
            Boolean waiveFee,
            @Min(0) @Max(999999999999L) Long partsPaise,
            @Min(0) @Max(999999999999L) Long labourPaise,
            @Min(0) @Max(999999999999L) Long payablePaise,
            @Size(max = 2000) String notes,
            Boolean replacement,
            String outcome,
            @Valid ChargerRegistry.Change asset,
            @Positive Long technicianId,
            LocalDateTime serviceEndsAt) {}

    record Evidence(
            @NotNull Long version,
            @NotNull @Pattern(regexp = "[A-Z_]{1,40}") String kind,
            @NotNull @Pattern(regexp = "[a-zA-Z0-9_-]{1,130}\\.(jpg|jpeg|png|pdf|mp4)")
                    String fileName,
            @NotBlank String mime,
            @Positive long bytes,
            @NotNull @Pattern(regexp = "[a-f0-9]{64}") String sha256) {}

    record Claim(
            long id,
            long warrantyId,
            long assetId,
            long requestId,
            long customerId,
            long companyId,
            String status,
            String decision,
            long version,
            LocalDateTime dueAt,
            LocalDateTime disputeUntil,
            boolean inspectionDone,
            boolean refundDue,
            boolean accepted,
            long payable,
            boolean replacement,
            Long successorAsset) {
        boolean is(String... allowed) {
            return Arrays.asList(allowed).contains(status);
        }
    }

    static void require(boolean ok) {
        if (!ok)
            throw new ResponseStatusException(
                    CONFLICT, "Check claim state, eligibility, version and payment");
    }

    static ResponseStatusException missing() {
        return new ResponseStatusException(NOT_FOUND);
    }

    static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    boolean admin(Jwt jwt) {
        return "ADMIN".equals(jwt.getClaimAsString("accountType"));
    }

    Warranties.Scope scope(Jwt jwt) {
        var s = warranties.scope(jwt);
        if ("EV_COMPANY".equals(jwt.getClaimAsString("accountType")))
            access.lockVerifiedCompany(s.id());
        return s;
    }

    Claim lock(long id) {
        return db.sql("SELECT * FROM warranty_claims WHERE id=? FOR UPDATE")
                .param(id)
                .query(Claim.class)
                .optional()
                .orElseThrow(Claims::missing);
    }

    Claim owned(Jwt jwt, long id) {
        var s = scope(jwt);
        var c =
                db.sql("SELECT * FROM warranty_claims WHERE id=? AND " + s.filter() + " FOR UPDATE")
                        .params(id, s.id())
                        .query(Claim.class)
                        .optional()
                        .orElseThrow(Claims::missing);
        if ("EV_COMPANY".equals(jwt.getClaimAsString("accountType")))
            access.lockAssignedRequest(s.id(), c.requestId);
        return c;
    }

    record Eligibility(boolean eligible, String result) {}

    Eligibility eligibility(Jwt jwt, long id, LocalDate date, Category category, String component) {
        long customer = scope(jwt).id();
        long asset =
                db.sql(
                                "SELECT asset_id FROM warranty_details WHERE warranty_id=? AND"
                                        + " customer_id=?")
                        .params(id, customer)
                        .query(Long.class)
                        .optional()
                        .orElseThrow(Claims::missing);
        db.sql("SELECT asset_id FROM installed_chargers WHERE asset_id=? FOR UPDATE")
                .param(asset)
                .query(Long.class)
                .single();
        String result =
                db.sql(
                                """
                                SELECT CASE
                                WHEN a.status<>'ACTIVE' OR c.status<>'ACTIVE' OR c.verification_status<>'VERIFIED' THEN 'UNAVAILABLE'
                                WHEN w.state<>'VALID' OR ? NOT BETWEEN w.starts_on AND w.expires_on OR ?<DATE(a.installed_at_utc) THEN 'UNCOVERED'
                                WHEN DATEDIFF(UTC_DATE(),?) NOT BETWEEN 0 AND ? THEN 'OUTSIDE_WINDOW'
                                WHEN EXISTS(SELECT 1 FROM warranty_history h WHERE h.warranty_id=w.warranty_id AND h.action_name='SUSPEND'
                                AND DATE(h.occurred_at)<=? AND NOT EXISTS(SELECT 1 FROM warranty_history r WHERE r.warranty_id=h.warranty_id
                                AND r.entry_id>h.entry_id AND r.action_name='RESUME' AND DATE(r.occurred_at)<?)) THEN 'SUSPENDED'
                                WHEN EXISTS(SELECT 1 FROM warranty_claims x WHERE x.asset_id=a.asset_id AND x.incident_date=? AND x.component=?) THEN 'DUPLICATE'
                                WHEN rule.covered=0 THEN 'EXCLUDED'
                                WHEN rule.covered IS NULL THEN 'MANUAL_REVIEW' ELSE 'COVERED' END
                                FROM warranty_details w JOIN installed_chargers a USING(asset_id) JOIN ev_companies c USING(company_id)
                                LEFT JOIN warranty_plan_coverage_rules rule ON rule.plan_id=w.plan_id AND rule.component=? AND rule.category=?
                                WHERE w.warranty_id=? AND w.customer_id=? FOR UPDATE
                                """)
                        .params(
                                date,
                                date,
                                date,
                                window,
                                date,
                                date,
                                date,
                                component,
                                component,
                                category.name(),
                                id,
                                customer)
                        .query(String.class)
                        .optional()
                        .orElseThrow(Claims::missing);
        return new Eligibility(Set.of("MANUAL_REVIEW", "COVERED").contains(result), result);
    }

    Object submit(Jwt jwt, long id, Submission b) {
        long owner = scope(jwt).id();
        var e = eligibility(jwt, id, b.incidentDate, b.category, b.component);
        var old =
                db.sql(
                                "SELECT id FROM warranty_claims WHERE customer_id=? AND"
                                        + " request_key=? AND warranty_id=? AND incident_date=? AND"
                                        + " category=? AND component=? AND description=? AND"
                                        + " usage_details <=> ? AND error_code <=> ?")
                        .params(
                                owner,
                                b.requestKey,
                                id,
                                b.incidentDate,
                                b.category.name(),
                                b.component,
                                b.description,
                                b.usageDetails,
                                b.errorCode)
                        .query(Long.class)
                        .optional();
        if (old.isPresent()) return detail(jwt, old.get());
        require(e.eligible);
        try {
            db.sql(
                            """
                            INSERT INTO warranty_claims(warranty_id,asset_id,request_id,customer_id,company_id,category,component,incident_date,description,usage_details,error_code,request_key)
                            SELECT warranty_id,asset_id,request_id,customer_id,company_id,?,?,?,?,?,?,? FROM warranty_details JOIN installed_chargers USING(asset_id)
                            WHERE warranty_id=? AND customer_id=?
                            """)
                    .params(
                            b.category.name(),
                            b.component,
                            b.incidentDate,
                            b.description,
                            b.usageDetails,
                            b.errorCode,
                            b.requestKey,
                            id,
                            owner)
                    .update();
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "Duplicate incident or key");
        }
        var c = lock(inserted());
        move(
                c,
                jwt.getSubject(),
                "submit",
                "SUBMITTED",
                e.result,
                null,
                b.category == Category.SAFETY_CONCERN ? 4 : responseHours);
        if (db.sql(
                                "SELECT COUNT(*) FROM warranty_claims WHERE asset_id=? AND id<>?"
                                        + " AND (component=? OR incident_date=?)")
                        .params(c.assetId, c.id, b.component, b.incidentDate)
                        .query(Long.class)
                        .single()
                > 0) flag(c, "REPEAT_OR_DUPLICATE");
        if (b.category == Category.SAFETY_CONCERN) {
            flag(c, "SAFETY");
            events.record(
                    "CUSTOMER:" + owner,
                    "CLAIM_STOP_USE_CONTACT_INSTALLER",
                    "WARRANTY_CLAIM",
                    c.id);
        }
        return detail(jwt, c.id);
    }

    long inserted() {
        return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    Object list(Jwt jwt, String queue, Map<String, String> f, int page) {
        var s = scope(jwt);
        String sql =
                "SELECT"
                    + " id,asset_id,request_id,warranty_id,customer_id,company_id,category,component,incident_date,status,decision,version,due_at,created_at,resolved_at,payable"
                    + " FROM warranty_claims WHERE "
                        + s.filter();
        List<Object> args = new ArrayList<>();
        args.add(s.id());
        for (String field :
                List.of(
                        "customer_id",
                        "company_id",
                        "asset_id",
                        "warranty_id",
                        "status",
                        "category",
                        "from",
                        "to")) {
            String key = field.replace("_id", "Id");
            if (f.containsKey(key)) {
                sql +=
                        switch (field) {
                            case "from" -> " AND created_at>=?";
                            case "to" -> " AND created_at<DATE_ADD(?,INTERVAL 1 DAY)";
                            default -> " AND " + field + "=?";
                        };
                args.add(f.get(key));
            }
        }
        if (queue != null)
            sql +=
                    switch (queue) {
                        case "overdue" -> " AND due_at<UTC_TIMESTAMP(6)";
                        case "disputes" -> " AND status IN ('CUSTOMER_DISPUTED','ADMIN_REVIEW')";
                        default ->
                                " AND EXISTS(SELECT 1 FROM warranty_claim_risk_flags f WHERE"
                                        + " f.claim_id=warranty_claims.id)";
                    };
        args.add(50L * page);
        return db.sql(sql + " ORDER BY id DESC LIMIT 50 OFFSET ?")
                .params(args)
                .query()
                .listOfRows();
    }

    Object detail(Jwt jwt, long id) {
        Claim c = owned(jwt, id);
        var result =
                new LinkedHashMap<String, Object>(
                        db.sql("SELECT * FROM warranty_claims WHERE id=?")
                                .param(id)
                                .query()
                                .singleRow());
        result.remove("request_key");
        if (admin(jwt))
            result.put(
                    "riskFlags",
                    rows("SELECT * FROM warranty_claim_risk_flags WHERE claim_id=?", id));
        result.put("invoices", billing.invoices(c.id));
        return result;
    }

    Object rows(String query, long id) {
        return db.sql(query).param(id).query().listOfRows();
    }

    Object view(Jwt jwt, long id, String view) {
        var c = owned(jwt, id);
        return switch (view) {
            case "documents" ->
                    rows(
                            "SELECT kind,file_name,mime,bytes,sha256,uploaded_at,verification FROM"
                                    + " warranty_claim_documents WHERE claim_id=?",
                            id);
            case "invoices" -> billing.invoices(id);
            case "payment-history" ->
                    rows(
                            """
                            SELECT i.invoice_id,i.purpose,o.receipt,o.state AS order_state,p.payment_id,p.amount_paise,p.state AS payment_state,
                            f.receipt AS refund_receipt,f.amount_paise AS refund_paise,f.state AS refund_state FROM invoices i
                            LEFT JOIN payment_orders o USING(invoice_id) LEFT JOIN payments p USING(gateway_order_id) LEFT JOIN refunds f USING(payment_id)
                            WHERE i.claim_id=?
                            """,
                            id);
            case "asset-history" ->
                    Map.of(
                            "assets",
                            rows(
                                    "SELECT h.* FROM charger_history h JOIN installed_chargers a"
                                            + " USING(asset_id) WHERE a.request_id=?",
                                    c.requestId),
                            "warranties",
                            rows(
                                    "SELECT h.* FROM warranty_history h JOIN charger_warranties w"
                                            + " USING(warranty_id) JOIN installed_chargers a"
                                            + " USING(asset_id) WHERE a.request_id=?",
                                    c.requestId),
                            "renewals",
                            rows(
                                    "SELECT h.* FROM warranty_request_history h JOIN"
                                        + " warranty_requests r ON r.id=h.warranty_request_id JOIN"
                                        + " installed_chargers a USING(asset_id) WHERE"
                                        + " a.request_id=?",
                                    c.requestId),
                            "claims",
                            rows(
                                    "SELECT h.* FROM warranty_claim_history h JOIN warranty_claims"
                                            + " c ON c.id=h.claim_id WHERE c.request_id=?",
                                    c.requestId));
            default ->
                    rows(
                            "SELECT "
                                    + (admin(jwt) ? "actor," : "")
                                    + "version,action_name,status,reason,decision,scheduled_at,service_ends_at,"
                                    + (admin(jwt) || "EV_COMPANY".equals(jwt.getClaimAsString("accountType")) ? "technician_id," : "")
                                    + "parts_paise,labour_paise,payable,notes,occurred_at"
                                    + " FROM warranty_claim_history WHERE claim_id=? ORDER BY"
                                    + " version",
                            id);
        };
    }

    Object document(Jwt jwt, long id, Evidence d) {
        return document(jwt,id,d,null);
    }

    Object document(Jwt jwt, long id, Evidence d, byte[] content) {
        Claim c = owned(jwt, id);
        require(c.version == d.version && !c.is("CLOSED", "CANCELLED"));
        String type = d.fileName.substring(d.fileName.lastIndexOf('.') + 1);
        require(
                d.mime.equals(
                                Map.of(
                                                "jpg",
                                                "image/jpeg",
                                                "jpeg",
                                                "image/jpeg",
                                                "png",
                                                "image/png",
                                                "pdf",
                                                "application/pdf",
                                                "mp4",
                                                "video/mp4")
                                        .get(type))
                        && d.bytes <= 1048576L * (type.equals("mp4") ? 50 : 10));
        try {
            db.sql(
                            "INSERT INTO"
                                + " warranty_claim_documents(claim_id,uploader,kind,file_name,mime,bytes,sha256)"
                                + " VALUES(?,?,?,?,?,?,?)")
                    .params(id, jwt.getSubject(), d.kind, d.fileName, d.mime, d.bytes, d.sha256)
                    .update();
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT);
        }
        if (content != null) {
            db.sql("INSERT INTO warranty_claim_document_content VALUES(?,?,?)")
                    .params(id,d.sha256,content).update();
            db.sql("UPDATE warranty_claim_documents SET verification='SCANNED' WHERE claim_id=? AND sha256=?")
                    .params(id,d.sha256).update();
        }
        move(c, jwt.getSubject(), "document", c.status, d.kind + " " + d.sha256, null, -1);
        return detail(jwt, id);
    }

    record StoredEvidence(String fileName, byte[] content) {}

    StoredEvidence downloadEvidence(Jwt jwt,long id,String hash) {
        owned(jwt,id);
        return db.sql("""
                SELECT d.file_name,b.content FROM warranty_claim_documents d
                JOIN warranty_claim_document_content b USING(claim_id,sha256)
                WHERE d.claim_id=? AND d.sha256=? AND d.verification='SCANNED'
                """).params(id,hash).query(StoredEvidence.class).optional().orElseThrow(Claims::missing);
    }

    void checkEvidenceUpload(Jwt jwt,long id,long version) {
        Claim claim = owned(jwt,id);
        require(claim.version==version && !claim.is("CLOSED","CANCELLED"));
    }

    void purgeEvidence(Jwt jwt,long id,String hash,long version,String reason) {
        Claim claim = owned(jwt,id);
        require(admin(jwt) && claim.version==version && claim.is("CLOSED","CANCELLED"));
        if (db.sql("DELETE FROM warranty_claim_document_content WHERE claim_id=? AND sha256=?")
                .params(id,hash).update()!=1) throw missing();
        db.sql("UPDATE warranty_claim_documents SET verification='PURGED' WHERE claim_id=? AND sha256=?")
                .params(id,hash).update();
        move(claim,jwt.getSubject(),"document",claim.status,"Purged "+hash+": "+reason,null,-1);
    }

    void admins(Claim c, String event) {
        db.sql("SELECT admin_id FROM admins WHERE status='ACTIVE'")
                .query(Long.class)
                .list()
                .forEach(id -> events.record("ADMIN:" + id, event, "WARRANTY_CLAIM", c.id));
    }

    void flag(Claim c, String flag) {
        if (db.sql("INSERT IGNORE INTO warranty_claim_risk_flags(claim_id,flag) VALUES(?,?)")
                        .params(c.id, flag)
                        .update()
                == 1) admins(c, "CLAIM_" + flag);
    }

    void move(
            Claim c,
            String actor,
            String action,
            String next,
            String reason,
            Command cmd,
            int hours) {
        require(
                db.sql(
                                        """
                                        UPDATE warranty_claims SET status=?,version=version+1,
                                        due_at=CASE WHEN ?<0 THEN due_at WHEN ?=0 THEN NULL ELSE TIMESTAMPADD(HOUR,?,UTC_TIMESTAMP(6)) END,
                                        warned=IF(?<0,warned,FALSE),
                                        resolved_at=IF(?='RESOLVED',COALESCE(resolved_at,UTC_TIMESTAMP(6)),resolved_at),
                                        dispute_until=IF(? IN ('REJECTED','RESOLVED') AND ?<>-1,TIMESTAMPADD(DAY,?,UTC_TIMESTAMP(6)),dispute_until)
                                        WHERE id=? AND version=?
                                        """)
                                .params(
                                        next,
                                        hours,
                                        hours,
                                        hours,
                                        hours,
                                        next,
                                        next,
                                        hours,
                                        disputeDays,
                                        c.id,
                                        c.version)
                                .update()
                        == 1);
        db.sql(
                        """
                        INSERT INTO warranty_claim_history(claim_id,version,actor,action_name,status,reason,decision,scheduled_at,parts_paise,labour_paise,payable,notes,technician_id,service_ends_at)
                        SELECT id,version,?,?,status,?,decision,?,?,?,payable,?,?,? FROM warranty_claims WHERE id=?
                        """)
                .params(
                        actor,
                        action,
                        reason,
                        cmd == null ? null : cmd.scheduledAt,
                        cmd == null ? null : cmd.partsPaise,
                        cmd == null ? null : cmd.labourPaise,
                        cmd == null ? null : cmd.notes,
                        cmd == null ? null : cmd.technicianId,
                        cmd == null ? null : cmd.serviceEndsAt,
                        c.id)
                .update();
        String event =
                "CLAIM_"
                        + switch (action) {
                            case "respond",
                                    "override",
                                    "resume",
                                    "reopen",
                                    "overdue",
                                    "document",
                                    "refund_required",
                                    "refunded" ->
                                    action.toUpperCase(Locale.ROOT);
                            default -> next;
                        };
        events.record("CUSTOMER:" + c.customerId, event, "WARRANTY_CLAIM", c.id);
        events.record("EV_COMPANY:" + c.companyId, event, "WARRANTY_CLAIM", c.id);
        if (Set.of("CUSTOMER_DISPUTED", "ADMIN_REVIEW", "PAYMENT_REVIEW").contains(next)
                || hours < 0 && action.equals("overdue")) admins(c, event);
    }

    Object action(Jwt jwt, long id, String action, Command b) {
        Claim c = owned(jwt, id);
        require(c.version == b.version);
        if (b.technicianId != null || b.serviceEndsAt != null) {
            require(Set.of("schedule-service","schedule","replacement").contains(action)
                    && b.technicianId != null && b.serviceEndsAt != null && b.scheduledAt != null);
        }
        // Customers may supply a reason and version only. No financial or operational fields.
        if ("CUSTOMER".equals(jwt.getClaimAsString("accountType"))
                && (b.partsPaise != null
                        || b.labourPaise != null
                        || b.payablePaise != null
                        || b.scheduledAt != null
                        || b.passed != null
                        || b.waiveFee != null
                        || b.notes != null
                        || b.replacement != null
                        || b.outcome != null
                        || b.asset != null)) throw new ResponseStatusException(BAD_REQUEST);
        if (Set.of("inspection", "schedule", "result", "approve", "quotation", "accept-quotation")
                .contains(action)) active(c);
        String next;
        int hours = serviceDays * 24;
        switch (action) {
            case "triage" -> {
                require(c.is("SUBMITTED"));
                next = "TRIAGED";
            }
            case "request-information" -> {
                require(c.is("TRIAGED"));
                next = "INFORMATION_REQUIRED";
            }
            case "respond" -> {
                require(c.is("INFORMATION_REQUIRED"));
                next = "TRIAGED";
                hours = responseHours;
            }
            case "inspection" -> {
                require(c.is("TRIAGED") && !c.inspectionDone);
                if (Boolean.TRUE.equals(b.waiveFee)) next = "INSPECTION_REQUIRED";
                else {
                    billing.issue(c, true);
                    next = "INSPECTION_PAYMENT_PENDING";
                }
            }
            case "schedule" -> {
                require(c.is("INSPECTION_REQUIRED", "INSPECTION_PAID") ||
                        (c.is("INSPECTION_SCHEDULED") && b.technicianId!=null));
                billing.gate(c);
                future(b);
                assignVisit(c,b,"INSPECTION");
                next = "INSPECTION_SCHEDULED";
            }
            case "result" -> {
                require(c.is("INSPECTION_SCHEDULED") && b.passed != null);
                billing.gate(c);
                arrived(id, "schedule");
                jobs.start("INSPECTION",id);
                jobs.finish("INSPECTION",id,"COMPLETED");
                db.sql("UPDATE warranty_claims SET inspection_done=TRUE WHERE id=?")
                        .param(id)
                        .update();
                next = b.passed ? "INSPECTION_PASSED" : "INSPECTION_FAILED";
            }
            case "approve", "reject", "quotation", "override" -> {
                boolean override = action.equals("override");
                require(
                        override
                                ? c.is("ADMIN_REVIEW")
                                : c.is("TRIAGED", "INSPECTION_PASSED")
                                        || action.equals("reject") && c.is("INSPECTION_FAILED"));
                require(c.successorAsset == null && !c.accepted);
                if (override)
                    require(
                            db.sql(
                                                    "SELECT COUNT(*) FROM warranty_claim_history"
                                                        + " WHERE claim_id=? AND action_name IN"
                                                        + " ('service-start','service-complete','finalize-replacement')")
                                            .param(id)
                                            .query(Integer.class)
                                            .single()
                                    == 0);
                String decision =
                        switch (action) {
                            case "approve" -> "FULLY_COVERED";
                            case "reject" -> "EXCLUDED";
                            case "quotation" -> "QUOTE";
                            default -> b.outcome;
                        };
                require(decision != null);
                if (!decision.equals("EXCLUDED")) active(c);
                long payable = 0;
                switch (decision) {
                    case "FULLY_COVERED" -> {
                        next = "APPROVED";
                        hours = serviceDays * 24;
                    }
                    case "EXCLUDED" -> {
                        next = "REJECTED";
                        hours = disputeDays * 24;
                    }
                    case "QUOTE" -> {
                        long total = cost(b);
                        require(
                                b.payablePaise != null
                                        && b.payablePaise > 0
                                        && b.payablePaise <= total);
                        payable = b.payablePaise;
                        decision = payable == total ? "CUSTOMER_PAYABLE" : "PARTIALLY_COVERED";
                        next = "PARTIALLY_APPROVED";
                    }
                    default -> throw new ResponseStatusException(BAD_REQUEST);
                }
                require(c.inspectionDone || billing.lock(id).isEmpty());
                db.sql(
                                "UPDATE warranty_claims SET"
                                    + " decision=?,payable=?,replacement=?,refund_due=refund_due OR"
                                    + " (? AND inspection_done) WHERE id=?")
                        .params(
                                decision,
                                payable,
                                Boolean.TRUE.equals(b.replacement),
                                Set.of("FULLY_COVERED", "PARTIALLY_COVERED").contains(decision),
                                id)
                        .update();
            }
            case "accept-quotation" -> {
                require(c.is("PARTIALLY_APPROVED") && !c.accepted && c.payable > 0);
                billing.issue(c, false);
                db.sql("UPDATE warranty_claims SET accepted=TRUE WHERE id=?").param(id).update();
                next = "SERVICE_PAYMENT_PENDING";
            }
            case "schedule-service" -> {
                require((c.is("APPROVED", "SERVICE_PAID") || c.is("SERVICE_SCHEDULED") && b.technicianId!=null)
                        && !c.replacement);
                active(c);
                billing.gate(c);
                future(b);
                assignVisit(c,b,"REPAIR");
                next = "SERVICE_SCHEDULED";
            }
            case "service-start" -> {
                require(c.is("SERVICE_SCHEDULED"));
                active(c);
                billing.gate(c);
                arrived(id, "schedule-service");
                db.sql("""
                        SELECT technician_id FROM warranty_claim_history WHERE claim_id=? AND action_name='schedule-service'
                        ORDER BY version DESC LIMIT 1
                        """).param(id).query(Long.class).optional().ifPresent(tech->jobs.startAssigned("REPAIR",id,tech));
                next = "IN_SERVICE";
                hours = serviceDays * 48;
            }
            case "service-complete" -> {
                require(c.is("IN_SERVICE") && b.notes != null && !b.notes.isBlank());
                active(c);
                billing.gate(c);
                require(cost(b) >= c.payable);
                next = "REPAIR_COMPLETED";
                jobs.finish("REPAIR",id,"COMPLETED");
            }
            case "replacement" -> {
                active(c);
                billing.gate(c);
                if (c.is("REPLACEMENT_APPROVED") && b.technicianId==null) {
                    require(b.notes != null && !b.notes.isBlank());
                    jobs.start("REPLACEMENT",id);
                    next = "REPLACEMENT_IN_PROGRESS";
                } else {
                    require(
                            c.is("APPROVED", "SERVICE_PAID", "IN_SERVICE","REPLACEMENT_APPROVED")
                                    && (!c.accepted || c.replacement));
                    jobs.finish("REPAIR",id,"CANCELLED");
                    if (b.technicianId!=null) {
                        future(b);
                        assignVisit(c,b,"REPLACEMENT");
                    }
                    next = "REPLACEMENT_APPROVED";
                }
            }
            case "finalize-replacement" -> {
                require(c.is("REPLACEMENT_IN_PROGRESS") && b.asset != null && cost(b) >= c.payable);
                active(c);
                billing.gate(c);
                transfer(jwt, c, b);
                jobs.finish("REPLACEMENT",id,"COMPLETED");
                next = "REPLACEMENT_COMPLETED";
            }
            case "resolve" -> {
                require(c.is("REPAIR_COMPLETED", "REPLACEMENT_COMPLETED"));
                billing.gate(c);
                next = "RESOLVED";
                hours = disputeDays * 24;
            }
            case "cancel" -> {
                require(
                        c.is(
                                "SUBMITTED",
                                "TRIAGED",
                                "INFORMATION_REQUIRED",
                                "INSPECTION_REQUIRED",
                                "INSPECTION_PAYMENT_PENDING",
                                "INSPECTION_PAID",
                                "INSPECTION_SCHEDULED",
                                "PARTIALLY_APPROVED",
                                "SERVICE_PAYMENT_PENDING"));
                billing.lock(id);
                billing.close(id);
                db.sql(
                                "UPDATE warranty_claims SET refund_due=refund_due OR NOT"
                                        + " inspection_done WHERE id=?")
                        .param(id)
                        .update();
                next = "CANCELLED";
                jobs.finish("INSPECTION",id,"CANCELLED");
                hours = 0;
            }
            case "dispute" -> {
                require(
                        c.is("PARTIALLY_APPROVED", "SERVICE_PAYMENT_PENDING", "PAYMENT_REVIEW")
                                || c.is("REJECTED", "RESOLVED") && now().isBefore(c.disputeUntil));
                next = "CUSTOMER_DISPUTED";
                hours = 72;
            }
            case "resume" -> {
                require(c.is("ADMIN_REVIEW"));
                next =
                        db.sql(
                                        """
                                        SELECT status FROM warranty_claim_history WHERE claim_id=? AND status NOT IN
                                        ('ADMIN_REVIEW','CUSTOMER_DISPUTED','CLOSED','PAYMENT_REVIEW') ORDER BY version DESC LIMIT 1
                                        """)
                                .param(id)
                                .query(String.class)
                                .optional()
                                .orElseThrow(Claims::missing);
                if (!next.endsWith("_PAYMENT_PENDING") && !next.equals("PARTIALLY_APPROVED"))
                    billing.gate(c);
                if (Set.of("RESOLVED", "REJECTED").contains(next)) hours = 24 * disputeDays;
            }
            case "review", "reopen" -> {
                require(
                        action.equals("reopen")
                                ? c.is("CLOSED")
                                : !c.is("CANCELLED", "CLOSED", "ADMIN_REVIEW"));
                next = "ADMIN_REVIEW";
                hours = 72;
            }
            case "close" -> {
                require(
                        c.is("RESOLVED", "REJECTED") && !now().isBefore(c.disputeUntil)
                                || admin(jwt)
                                        && c.is("ADMIN_REVIEW")
                                        && db.sql(
                                                                "SELECT COUNT(*) FROM"
                                                                    + " warranty_claim_history"
                                                                    + " WHERE claim_id=? AND status"
                                                                    + " IN ('REJECTED','RESOLVED')")
                                                        .param(id)
                                                        .query(Integer.class)
                                                        .single()
                                                > 0);
                billing.gate(c);
                billing.close(id);
                next = "CLOSED";
                hours = 0;
            }
            default -> throw missing();
        }
        move(c, jwt.getSubject(), action, next, b.reason, b, hours);
        return detail(jwt, id);
    }

    private void assignVisit(Claim c, Command b,String kind) {
        if (b.technicianId==null) return;
        if (!kind.equals("REPAIR")) jobs.requirePortal(c.companyId,b.technicianId);
        require(b.serviceEndsAt.isAfter(b.scheduledAt)
                && !b.serviceEndsAt.isAfter(b.scheduledAt.plusDays(1)));
        require(db.sql("""
                SELECT COUNT(*) FROM installation_technicians
                WHERE technician_id=? AND company_id=? AND active=TRUE
                """).params(b.technicianId,c.companyId).query(Long.class).single()==1);
        require(db.sql("""
                SELECT COUNT(*) FROM installation_requests
                WHERE technician_id=? AND completed_at_utc IS NULL AND starts_at_utc<? AND ends_at_utc>?
                """).params(b.technicianId,b.serviceEndsAt,b.scheduledAt).query(Long.class).single()==0);
        require(db.sql("""
                SELECT COUNT(*) FROM warranty_claim_history h JOIN warranty_claims c ON c.id=h.claim_id
                WHERE h.technician_id=? AND c.status IN ('SERVICE_SCHEDULED','IN_SERVICE')
                  AND h.scheduled_at<? AND h.service_ends_at>? AND c.id<>?
                  AND h.version=(SELECT MAX(x.version) FROM warranty_claim_history x
                    WHERE x.claim_id=c.id AND x.action_name='schedule-service')
                """).params(b.technicianId,b.serviceEndsAt,b.scheduledAt,c.id).query(Long.class).single()==0);
        jobs.offer(c.companyId,b.technicianId,kind,c.id,b.scheduledAt,b.serviceEndsAt);
    }

    long cost(Command b) {
        require(b.partsPaise != null && b.labourPaise != null);
        return b.partsPaise + b.labourPaise;
    }

    void future(Command b) {
        require(
                b.scheduledAt != null
                        && b.scheduledAt.isAfter(now())
                        && b.scheduledAt.isBefore(now().plusDays(serviceDays)));
    }

    void arrived(long id, String action) {
        require(
                db.sql(
                                        "SELECT scheduled_at<=UTC_TIMESTAMP(6) FROM warranty_claim_history WHERE"
                                                + " claim_id=? AND action_name=? ORDER BY version DESC LIMIT 1")
                                .params(id, action)
                                .query(Integer.class)
                                .optional().orElse(0)
                        == 1);
    }

    void active(Claim c) {
        require(
                db.sql(
                                """
                                SELECT w.warranty_id FROM charger_warranties w JOIN installed_chargers a USING(asset_id)
                                WHERE w.warranty_id=? AND a.asset_id=? AND a.status='ACTIVE' AND w.state='VALID' FOR UPDATE
                                """)
                        .params(c.warrantyId, c.assetId)
                        .query(Long.class)
                        .optional()
                        .isPresent());
    }

    void transfer(Jwt jwt, Claim c, Command b) {
        require(
                db.sql(
                                "SELECT id FROM warranty_requests WHERE asset_id=? AND open_family"
                                        + " IS NOT NULL FOR UPDATE")
                        .param(c.assetId)
                        .query(Long.class)
                        .list()
                        .isEmpty());
        require(
                db.sql(
                                "SELECT id FROM warranty_claims WHERE asset_id=? AND id<>? AND"
                                    + " status NOT IN ('CANCELLED','CLOSED','REJECTED','RESOLVED')"
                                    + " FOR UPDATE")
                        .params(c.assetId, c.id)
                        .query(Long.class)
                        .list()
                        .isEmpty());
        require(
                db.sql(
                                        """
                                        SELECT COUNT(*) FROM charger_warranties x JOIN warranty_plans p ON p.plan_id=x.plan_id
                                        JOIN charger_warranties y ON y.asset_id=x.asset_id AND y.warranty_id>x.warranty_id
                                        JOIN warranty_plans q ON q.plan_id=y.plan_id AND q.family=p.family
                                        WHERE x.asset_id=? AND x.state='VALID' AND y.state='VALID'
                                        AND LEAST(x.expires_on,y.expires_on)>=GREATEST(UTC_DATE(),x.starts_on,y.starts_on)
                                        """)
                                .param(c.assetId)
                                .query(Long.class)
                                .single()
                        == 0);
        var ids =
                db.sql(
                                "SELECT warranty_id FROM charger_warranties WHERE asset_id=? AND"
                                        + " state='VALID' AND expires_on>=UTC_DATE() FOR UPDATE")
                        .param(c.assetId)
                        .query(Long.class)
                        .list();
        // Preserve the original purchase chain so a later refund can cancel transferred terms.
        var asset = registry.replace(jwt, c.assetId, b.asset);
        db.sql("UPDATE warranty_claims SET successor_asset=? WHERE id=?")
                .params(asset.id(), c.id)
                .update();
        for (long original : ids) {
            db.sql(
                            "UPDATE charger_warranties SET state='SUSPENDED',version=version+1"
                                    + " WHERE warranty_id=?")
                    .param(original)
                    .update();
            warranties.audit(original, jwt.getSubject(), "SUSPEND", b.reason);
            db.sql(
                            """
                            INSERT INTO charger_warranties(asset_id,plan_id,starts_on,expires_on,next_notice)
                            SELECT ?,plan_id,GREATEST(starts_on,UTC_DATE()),expires_on,UTC_DATE() FROM charger_warranties WHERE warranty_id=?
                            """)
                    .params(asset.id(), original)
                    .update();
            long successor = inserted();
            db.sql("INSERT INTO warranty_claim_transfers VALUES(?,?,?)")
                    .params(c.id, original, successor)
                    .update();
            warranties.audit(successor, jwt.getSubject(), "TRANSFER", b.reason);
        }
    }

    void recover(long id) {
        Claim c = lock(id);
        if (db.sql(
                                "SELECT COUNT(*) FROM warranty_claims WHERE id=? AND NOT warned AND"
                                        + " due_at<UTC_TIMESTAMP(6)")
                        .param(id)
                        .query(Integer.class)
                        .single()
                > 0) {
            db.sql("UPDATE warranty_claims SET warned=TRUE WHERE id=?").param(id).update();
            move(c, "SYSTEM", "overdue", c.status, "Response deadline passed", null, -1);
            c = lock(id);
        }
        for (var x : billing.lock(id)) {
            if (x.captured() == 0) continue;
            boolean refund = x.inspection() ? c.refundDue : c.is("CANCELLED");
            if (refund) {
                if (x.refunded() > 0 && x.refunded() < x.captured()) flag(c, "PARTIAL_REFUND");
                if (x.refunded() < x.captured()
                        && db.sql(
                                                """
                                                SELECT COUNT(*) FROM payment_orders o JOIN invoices i USING(invoice_id)
                                                JOIN payments p USING(gateway_order_id) JOIN refunds f USING(payment_id)
                                                WHERE i.claim_id=? AND i.purpose=? AND f.state='FAILED'
                                                """)
                                        .params(id, x.purpose())
                                        .query(Long.class)
                                        .single()
                                > 0) flag(c, "REFUND_FAILED");
                String event = x.refunded() == x.captured() ? "refunded" : "refund_required";
                if (db.sql(
                                        "SELECT COUNT(*) FROM warranty_claim_history WHERE"
                                                + " claim_id=? AND action_name=? AND reason=?")
                                .params(id, event, x.purpose())
                                .query(Integer.class)
                                .single()
                        == 0) {
                    move(c, "SYSTEM", event, c.status, x.purpose(), null, -1);
                    c = lock(id);
                }
                continue;
            }
            if (!x.paid()) {
                if (x.refunded() == 0
                        && !x.pending()
                        && x.captured() < x.amount()
                        && c.is("INSPECTION_PAYMENT_PENDING", "SERVICE_PAYMENT_PENDING")) continue;
                flag(c, "PAYMENT_EXCEPTION");
                if (!c.is(
                        "PAYMENT_REVIEW",
                        "ADMIN_REVIEW",
                        "CUSTOMER_DISPUTED",
                        "CLOSED",
                        "CANCELLED")) {
                    move(
                            c,
                            "SYSTEM",
                            "payment-review",
                            "PAYMENT_REVIEW",
                            "Review payment ledger",
                            null,
                            72);
                }
                return;
            }
            if (c.is(x.inspection() ? "INSPECTION_PAYMENT_PENDING" : "SERVICE_PAYMENT_PENDING")) {
                billing.close(id);
                move(
                        c,
                        "SYSTEM",
                        "payment",
                        x.inspection() ? "INSPECTION_PAID" : "SERVICE_PAID",
                        x.purpose(),
                        null,
                        serviceDays * 24);
                return;
            }
        }
    }
}
