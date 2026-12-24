package com.evms.Ev.managment.System.installation.tracking;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/customers/installation-requests/{id}", "/api/companies/installation-requests/{id}"})
public class InstallationTrackingController {
    private final InstallationTracking tracking;

    @GetMapping("/timeline")
    public InstallationTracking.Timeline timeline(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return tracking.timeline(jwt, id);
    }

    @GetMapping("/progress")
    public InstallationTracking.Progress progress(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return tracking.progress(jwt, id);
    }
}
