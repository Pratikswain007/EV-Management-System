package com.evms.Ev.managment.System.installation.controller;

import java.time.OffsetDateTime;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.dto.CreateTechnicianRequest;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.ScheduleRequest;
import com.evms.Ev.managment.System.installation.dto.TechnicianResponse;
import com.evms.Ev.managment.System.installation.service.InstallationSchedulingService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@RestController
@RequestMapping("/api/companies")
public class InstallationSchedulingController {

    public record TechnicianAssignment(@NotNull @Positive Long technicianId) {
    }

    public record TechnicianStatus(@NotNull Boolean active) {
    }

    private final InstallationSchedulingService scheduling;

    public InstallationSchedulingController(InstallationSchedulingService scheduling) {
        this.scheduling = scheduling;
    }

    @PutMapping("/installation-requests/{id}/reschedule")
    public InstallationRequestResponse reschedule(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @RequestParam @Positive int attemptNumber, @Valid @RequestBody ScheduleRequest input) {
        return scheduling.reschedule(companyId(jwt), id, input, attemptNumber);
    }

    @PutMapping("/installation-requests/{id}/schedule")
    public InstallationRequestResponse schedule(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody ScheduleRequest input) {
        return scheduling.schedule(companyId(jwt), id, input);
    }

    @GetMapping("/installation-requests/calendar")
    public PagedModel<InstallationRequestResponse> calendar(@AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var pageable = pageRequest(page, size, Sort.by("startsAtUtc", "requestId"));
        return new PagedModel<>(scheduling.calendar(companyId(jwt), from, to, pageable));
    }

    @PostMapping("/technicians")
    @ResponseStatus(HttpStatus.CREATED)
    public TechnicianResponse register(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateTechnicianRequest input) {
        return scheduling.register(companyId(jwt), input);
    }

    @GetMapping("/technicians")
    public PagedModel<TechnicianResponse> roster(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var pageable = pageRequest(page, size, Sort.by("displayName", "technicianId"));
        return new PagedModel<>(scheduling.roster(companyId(jwt), pageable));
    }

    @PatchMapping("/technicians/{id}/status")
    public TechnicianResponse setActive(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody TechnicianStatus input) {
        return scheduling.setActive(companyId(jwt), id, input.active());
    }

    @PutMapping("/installation-requests/{id}/technician")
    public InstallationRequestResponse assign(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody TechnicianAssignment input) {
        return scheduling.assign(companyId(jwt), id, input.technicianId());
    }

    @DeleteMapping("/installation-requests/{id}/technician")
    public InstallationRequestResponse unassign(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return scheduling.unassign(companyId(jwt), id);
    }

    private static long companyId(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }

    private static PageRequest pageRequest(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use a nonnegative page, a size from 1 to 100 and a supported page offset.");
        }
        return PageRequest.of(page, size, sort);
    }
}
