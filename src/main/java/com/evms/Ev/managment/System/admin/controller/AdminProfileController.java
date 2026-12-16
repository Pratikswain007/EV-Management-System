package com.evms.Ev.managment.System.admin.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.common.profile.ChangePasswordRequest;
import com.evms.Ev.managment.System.admin.dto.AdminResponse;
import com.evms.Ev.managment.System.admin.service.AdminProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admins/me")
public class AdminProfileController {

    private final AdminProfileService profiles;

    public AdminProfileController(AdminProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public AdminResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.getProfile(jwt.<Number>getClaim("accountId").longValue());
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        profiles.changePassword(jwt.<Number>getClaim("accountId").longValue(), request);
    }
}
