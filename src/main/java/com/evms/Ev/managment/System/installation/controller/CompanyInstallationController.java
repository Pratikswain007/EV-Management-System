package com.evms.Ev.managment.System.installation.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.installation.dto.InstallationAttemptResponse;
import com.evms.Ev.managment.System.installation.dto.AttemptRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.QuotationRequest;
import com.evms.Ev.managment.System.installation.dto.RejectionRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

@RestController
@RequestMapping("/api/companies/installation-requests")
public class CompanyInstallationController {

    private final CompanyInstallationService installations;

    public CompanyInstallationController(CompanyInstallationService installations) {
        this.installations = installations;
    }

    @GetMapping
    public PagedModel<InstallationRequestResponse> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) InstallationStatus status,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt", "requestId"));
        return new PagedModel<>(installations.list(companyId(jwt), status, pageable));
    }

    @GetMapping("/{id}/attempts")
    public PagedModel<InstallationAttemptResponse> history(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid history page or size.");
        }
        return new PagedModel<>(installations.history(companyId(jwt), id, PageRequest.of(page, size)));
    }

    @PatchMapping("/{id}/missed")
    public InstallationRequestResponse missed(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody AttemptRequest<AttemptRequest.MissedReason> input) {
        return installations.missed(companyId(jwt), id, input);
    }

    @PatchMapping("/{id}/fail")
    public InstallationRequestResponse fail(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody AttemptRequest<AttemptRequest.FailureReason> input) {
        return installations.fail(companyId(jwt), id, input);
    }

    @GetMapping("/{id}")
    public InstallationRequestResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return installations.get(companyId(jwt), id);
    }

    @PatchMapping("/{id}/accept")
    public InstallationRequestResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return installations.accept(companyId(jwt), id);
    }

    @PatchMapping("/{id}/reject")
    public InstallationRequestResponse reject(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody RejectionRequest input) {
        return installations.reject(companyId(jwt), id, input.rejectionReason());
    }

    @PatchMapping("/{id}/start")
    public InstallationRequestResponse start(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return installations.start(companyId(jwt), id);
    }

    @PatchMapping("/{id}/complete")
    public InstallationRequestResponse complete(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return installations.complete(companyId(jwt), id);
    }

    @PutMapping("/{id}/quotation")
    public InstallationRequestResponse issueQuotation(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id, @Valid @RequestBody QuotationRequest input) {
        return installations.issueQuotation(companyId(jwt), id, input);
    }

    private long companyId(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
