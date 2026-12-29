package com.evms.Ev.managment.System.warranty;

import static com.evms.Ev.managment.System.warranty.Claims.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

@RestController
@RequiredArgsConstructor
class ClaimController {
    static final String C = "/api/customers/warranty-claims",
            V = "/api/companies/warranty-claims",
            A = "/api/admins/warranty-claims",
            W = "/api/customers/warranties/{id}";
    private final Claims claims;

    @PostMapping("/api/companies/warranties/plans/{id}/claim-rules")
    void rule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Rule rule) {
        claims.rule(jwt, id, rule);
    }

    @GetMapping(W + "/claim-eligibility")
    Object eligibility(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @RequestParam LocalDate incidentDate,
            @RequestParam Category category,
            @RequestParam @Pattern(regexp = "[A-Z0-9_]{1,64}") String component) {
        return claims.eligibility(jwt, id, incidentDate, category, component);
    }

    @PostMapping(W + "/claims")
    Object submit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody Submission body) {
        return claims.submit(jwt, id, body);
    }

    @GetMapping({C, V, A, A + "/{queue:overdue|disputes|risk-review}"})
    Object list(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable(required = false) String queue,
            @RequestParam Map<String, String> filters,
            @RequestParam(defaultValue = "0") @Min(0) int page) {
        return claims.list(jwt, queue, filters, page);
    }

    @GetMapping({C + "/{id}", V + "/{id}", A + "/{id}"})
    Object detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return claims.detail(jwt, id);
    }

    @GetMapping({
        C + "/{id}/{view:history|documents|invoices}",
        V + "/{id}/{view:history|documents|invoices}",
        A + "/{id}/{view:history|documents|payment-history|asset-history|invoices}"
    })
    Object view(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable String view) {
        return claims.view(jwt, id, view);
    }

    @PostMapping({
        C + "/{id}/{action:respond|accept-quotation|cancel|dispute}",
        V
                + "/{id}/{action:triage|request-information|inspection|approve|reject|quotation|schedule-service|service-start|service-complete|replacement|resolve|close|cancel}",
        V + "/{id}/inspection/{action:schedule|result}",
        A + "/{id}/{action:review|resume|override|reopen|close|finalize-replacement}"
    })
    Object act(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @PathVariable String action,
            @Valid @RequestBody Command cmd) {
        return claims.action(jwt, id, action, cmd);
    }

    @PostMapping({C + "/{id}/documents", V + "/{id}/documents", A + "/{id}/documents"})
    Object evidence(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @RequestBody @Valid Evidence doc) {
        return claims.document(jwt, id, doc);
    }
}
