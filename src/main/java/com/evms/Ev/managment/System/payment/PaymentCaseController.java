package com.evms.Ev.managment.System.payment;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admins/payments/cases")
@RequiredArgsConstructor
class PaymentCaseController {
    private final PaymentCases cases;

    record Claim(@NotNull @Pattern(regexp="ORDER|REFUND") String kind,
            @NotBlank @Size(max=40) String receipt) {}
    record Note(@NotBlank @Size(max=1000) String text) {}

    @PostMapping
    public PaymentCases.CaseRow claim(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Claim claim) {
        return cases.claim(claim.kind(), claim.receipt(), account(jwt));
    }

    @GetMapping
    public List<PaymentCases.CaseRow> list(@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="25") @Min(1) @Max(100) int size) {
        return cases.list(page, size);
    }

    @GetMapping("/{id}/history")
    public List<PaymentCases.Entry> history(@PathVariable long id, @RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="25") @Min(1) @Max(100) int size) {
        return cases.history(id, page, size);
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void note(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Note note) {
        cases.update(id, account(jwt), note.text());
    }

    @PostMapping("/{id}/recheck")
    @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public void recheck(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        cases.update(id, account(jwt), null);
    }

    record Decision(@NotBlank @Size(max = 1000) String reason) {}

    @GetMapping("/{id}")
    public PaymentCases.CaseRow detail(@PathVariable long id) {
        return cases.detail(id);
    }

    @PostMapping("/{id}/{action:resolve|escalate|merchant-review|reopen|resume}")
    public PaymentCases.CaseRow decide(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
            @PathVariable String action, @Valid @RequestBody Decision decision) {
        var command = PaymentCases.Action.valueOf(action.replace('-', '_').toUpperCase(java.util.Locale.ROOT));
        return cases.decide(id, account(jwt), command, decision.reason().strip());
    }

    private static long account(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
