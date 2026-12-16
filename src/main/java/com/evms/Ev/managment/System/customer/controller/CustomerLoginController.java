package com.evms.Ev.managment.System.customer.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.auth.dto.LoginRequest;
import com.evms.Ev.managment.System.auth.dto.LoginResponse;
import com.evms.Ev.managment.System.auth.service.AuthenticationService;
import com.evms.Ev.managment.System.common.enums.AccountType;

import jakarta.validation.Valid;

@RestController
public class CustomerLoginController {

    public static final String LOGIN_PATH = "/api/customers/login";

    private final AuthenticationService authentication;

    public CustomerLoginController(AuthenticationService authentication) {
        this.authentication = authentication;
    }

    @PostMapping(path = LOGIN_PATH, consumes = "application/json")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authentication.login(AccountType.CUSTOMER, request);
    }
}
