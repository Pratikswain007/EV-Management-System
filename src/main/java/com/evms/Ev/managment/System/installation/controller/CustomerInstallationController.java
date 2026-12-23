package com.evms.Ev.managment.System.installation.controller;

import java.net.URI;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.dto.CancelInstallationRequest;
import com.evms.Ev.managment.System.installation.dto.CreateInstallationRequest;
import com.evms.Ev.managment.System.installation.dto.InstallationAttemptResponse;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.RejectionRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.service.CustomerInstallationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

@RestController
@RequestMapping(CustomerInstallationController.PATH)
public class CustomerInstallationController {

    static final String PATH = "/api/customers/installation-requests";
    private static final Sort NEWEST_FIRST = Sort.by("createdAt", "requestId").descending();

    private final CustomerInstallationService installations;

    public CustomerInstallationController(CustomerInstallationService installations) {
        this.installations = installations;
    }

    @PostMapping
    public ResponseEntity<InstallationRequestResponse> create(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Pattern(regexp = "[A-Za-z0-9._~-]{1,128}") String key,
            @Valid @RequestBody CreateInstallationRequest input) {
        var result = installations.create(customerId(jwt), input, key);
        if (result.created()) {
            var location = URI.create(PATH + "/" + result.request().requestId());
            return ResponseEntity.created(location).body(result.request());
        }
        return ResponseEntity.ok(result.request());
    }

    @GetMapping
    public PagedModel<InstallationRequestResponse> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) InstallationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use a nonnegative page, a size from 1 to 100 and a supported page offset.");
        }
        var pageable = PageRequest.of(page, size, NEWEST_FIRST);
        return new PagedModel<>(installations.list(customerId(jwt), status, pageable));
    }

    @GetMapping("/{id}/attempts")
    public PagedModel<InstallationAttemptResponse> history(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid history page or size.");
        }
        return new PagedModel<>(installations.history(customerId(jwt), id, PageRequest.of(page, size)));
    }

    @GetMapping("/{id}")
    public InstallationRequestResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return installations.get(customerId(jwt), id);
    }

    @PatchMapping("/{id}/cancel")
    public InstallationRequestResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody CancelInstallationRequest input) {
        return installations.cancel(customerId(jwt), id, input.cancellationReason());
    }

    @PatchMapping("/{id}/quotation/approve")
    public InstallationRequestResponse approveQuotation(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id) {
        return installations.approveQuotation(customerId(jwt), id);
    }

    @PatchMapping("/{id}/quotation/reject")
    public InstallationRequestResponse rejectQuotation(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive long id, @Valid @RequestBody RejectionRequest input) {
        return installations.rejectQuotation(customerId(jwt), id, input.rejectionReason());
    }

    private long customerId(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
