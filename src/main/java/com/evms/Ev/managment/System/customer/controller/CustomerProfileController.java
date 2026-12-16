package com.evms.Ev.managment.System.customer.controller;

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
import com.evms.Ev.managment.System.customer.dto.CustomerProfileRequest;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.service.CustomerProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/customers/me")
public class CustomerProfileController {

    private final CustomerProfileService profiles;

    public CustomerProfileController(CustomerProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public CustomerResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.getProfile(jwt.<Number>getClaim("accountId").longValue());
    }

    @PutMapping
    public CustomerResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CustomerProfileRequest request) {
        return profiles.updateProfile(jwt.<Number>getClaim("accountId").longValue(), request);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {
        profiles.changePassword(jwt.<Number>getClaim("accountId").longValue(), request);
    }
}
