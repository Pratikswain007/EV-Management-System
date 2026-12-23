package com.evms.Ev.managment.System.installation.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.installation.dto.CompletionReportRequest;
import com.evms.Ev.managment.System.installation.dto.CompletionReportResponse;
import com.evms.Ev.managment.System.installation.service.CompletionReportService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class CompletionReportController {

    private static final String COMPANY = "/api/companies/installation-requests/{id}/completion-report";
    private static final String CUSTOMER = CustomerInstallationController.PATH + "/{id}";

    private final CompletionReportService reports;

    public record Confirmation(@Positive int reportVersion) {
    }

    public record Correction(@Positive int reportVersion, @NotBlank @Size(max = 2000) String customerFeedback) {
    }

    @PostMapping(COMPANY)
    public CompletionReportResponse submit(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody CompletionReportRequest input) {
        return reports.submit(accountId(jwt), id, input);
    }

    @GetMapping(COMPANY)
    public CompletionReportResponse companyReport(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @RequestParam(required = false) @Positive Integer version) {
        return reports.forCompany(accountId(jwt), id, version);
    }

    @GetMapping(CUSTOMER + "/completion-report")
    public CompletionReportResponse customerReport(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @RequestParam(required = false) @Positive Integer version) {
        return reports.forCustomer(accountId(jwt), id, version);
    }

    @PatchMapping(CUSTOMER + "/confirm")
    public CompletionReportResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody Confirmation input) {
        return reports.confirm(accountId(jwt), id, input.reportVersion());
    }

    @PatchMapping(CUSTOMER + "/request-correction")
    public CompletionReportResponse correct(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody Correction input) {
        return reports.requestCorrection(accountId(jwt), id, input.reportVersion(), input.customerFeedback());
    }

    private static long accountId(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
