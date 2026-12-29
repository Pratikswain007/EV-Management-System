package com.evms.Ev.managment.System.warranty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.evms.Ev.managment.System.warranty.WarrantySales.*;

@RestController
@RequiredArgsConstructor
public class WarrantyRequestController {
    private static final String C="/api/customers/warranties";
    private static final String V="/api/companies/warranties";
    private static final String A="/api/admins/warranties";
    private final WarrantySales sales;
    private final JdbcClient db;

    @GetMapping(V+"/policy")
    Policy policy(@AuthenticationPrincipal Jwt jwt) { return sales.policy(jwt); }
    @PutMapping(V+"/policy")
    void policy(@AuthenticationPrincipal Jwt jwt,@RequestBody @Valid Policy policy) { sales.policy(jwt,policy); }
    @PutMapping(V+"/plans/{id}/options")
    void options(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody @Valid Options options) {
        sales.options(jwt,id,options);
    }
    @GetMapping(A+"/policies")
    List<Map<String,Object>> policies() { return db.sql("SELECT * FROM warranty_policies").query().listOfRows(); }
    @GetMapping({A+"/revenue",V+"/revenue"})
    List<Map<String,Object>> revenue(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page) {
        boolean admin="ADMIN".equals(jwt.getClaimAsString("accountType"));
        return db.sql("""
            SELECT *,net_paise-commission_paise AS company_paise FROM warranty_revenue
            WHERE ? OR company_id=? ORDER BY invoice_id DESC LIMIT 50 OFFSET ?
            """).params(admin,jwt.<Number>getClaim("accountId").longValue(),50L*page).query().listOfRows();
    }
    @GetMapping(C+"/{id}/eligibility")
    Window eligibility(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) { return sales.eligibility(jwt,id); }
    @GetMapping(C+"/{id}/available-plans")
    List<Warranties.Plan> plans(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) { return sales.plans(jwt,id); }
    @GetMapping({C+"/{id}/coverage-history",V+"/{id}/coverage-history",A+"/{id}/coverage-history"})
    List<Warranties.Warranty> coverage(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return sales.coverage(jwt,id);
    }
    @PostMapping(C+"/{id}/{operation:extensions|renewals}")
    Detail apply(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable String operation,
                 @Valid @RequestBody Apply input) {
        return sales.apply(jwt,id,input,operation.equals("extensions")?"EXTENSION":"RENEWAL");
    }
    @GetMapping({C+"/requests",V+"/requests",A+"/requests"})
    List<Request> requests(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page,
                           @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return sales.list(jwt,page,size,false);
    }
    @GetMapping(A+"/requests/payment-review")
    List<Request> review(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page) {
        return sales.list(jwt,page,50,true);
    }
    @GetMapping({C+"/requests/{id}",V+"/requests/{id}",A+"/requests/{id}"})
    Detail detail(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) { return sales.detail(jwt,id); }
    @GetMapping({C+"/requests/{id}/history",V+"/requests/{id}/history",A+"/requests/{id}/history"})
    List<Map<String,Object>> history(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return sales.history(jwt,id);
    }
    @PostMapping({C+"/requests/{id}/{action:cancel}",V+"/requests/{id}/{action:review|inspection|approve|reject}"})
    Detail change(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable String action,
                  @RequestBody @Valid Change change) {
        return sales.change(jwt,id,action,change);
    }
    @PostMapping(V+"/requests/{id}/inspection/result")
    Detail result(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody @Valid Change change) {
        return sales.change(jwt,id,"result",change);
    }
    @PostMapping(A+"/requests/{id}/retry-issuance")
    void retry(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody @Valid Change change) {
        sales.retry(jwt,id,change);
    }
}
