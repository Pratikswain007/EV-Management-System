package com.evms.Ev.managment.System.company.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.evms.Ev.managment.System.company.dto.EvCompanyRegistrationRequest;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.service.EvCompanyRegistrationService;

import jakarta.validation.Valid;

@RestController
public class EvCompanyRegistrationController {

    public static final String REGISTRATION_PATH = "/api/companies/register";

    private final EvCompanyRegistrationService registration;

    public EvCompanyRegistrationController(EvCompanyRegistrationService registration) {
        this.registration = registration;
    }

    @PostMapping(path = REGISTRATION_PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public EvCompanyResponse register(@Valid @RequestBody EvCompanyRegistrationRequest request) {
        return registration.register(request);
    }
}
