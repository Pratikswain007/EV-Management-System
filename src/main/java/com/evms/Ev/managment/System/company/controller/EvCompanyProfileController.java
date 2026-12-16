package com.evms.Ev.managment.System.company.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.common.profile.ChangePasswordRequest;
import com.evms.Ev.managment.System.company.dto.EvCompanyProfileRequest;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.service.EvCompanyProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/companies/me")
public class EvCompanyProfileController {

    private final EvCompanyProfileService profiles;

    public EvCompanyProfileController(EvCompanyProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public EvCompanyResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.getProfile(jwt.<Number>getClaim("accountId").longValue());
    }

    @PutMapping
    public EvCompanyResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EvCompanyProfileRequest request) {
        return profiles.updateProfile(jwt.<Number>getClaim("accountId").longValue(), request);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        profiles.changePassword(jwt.<Number>getClaim("accountId").longValue(), request);
    }
}
