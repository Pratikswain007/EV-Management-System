package com.evms.Ev.managment.System.customer.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.customer.dto.CustomerRegistrationRequest;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.service.CustomerRegistrationService;

import jakarta.validation.Valid;

@RestController
public class CustomerRegistrationController {

    public static final String REGISTRATION_PATH = "/api/customers/register";

    private final CustomerRegistrationService registration;

    public CustomerRegistrationController(CustomerRegistrationService registration) {
        this.registration = registration;
    }

    @PostMapping(path = REGISTRATION_PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse register(@Valid @RequestBody CustomerRegistrationRequest request) {
        return registration.register(request);
    }
}
