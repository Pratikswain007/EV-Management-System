package com.evms.Ev.managment.System.company.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.evms.Ev.managment.System.common.registration.DuplicateAccountException;
import com.evms.Ev.managment.System.company.dto.EvCompanyRegistrationRequest;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.company.mapper.EvCompanyMapper;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@Service
@Validated
public class EvCompanyRegistrationService {
    private final NotificationEvents events;

    private final EvCompanyRepository repository;
    private final PasswordEncoder passwordEncoder;

    public EvCompanyRegistrationService(NotificationEvents events, EvCompanyRepository repository, PasswordEncoder passwordEncoder) {
        this.events = events;
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public EvCompanyResponse register(@NotNull @Valid EvCompanyRegistrationRequest request) {
        String email = request.email().toLowerCase(Locale.ROOT);
        if (repository.existsByEmail(email)) {
            throw new DuplicateAccountException("An account with that email already exists.");
        }

        String registrationNumber = optionalIdentifier(request.registrationNumber());
        String gstNumber = optionalIdentifier(request.gstNumber());
        if (registrationNumber != null && repository.existsByRegistrationNumber(registrationNumber)) {
            throw new DuplicateAccountException("A company with that registration number already exists.");
        }
        if (gstNumber != null && repository.existsByGstNumber(gstNumber)) {
            throw new DuplicateAccountException("A company with that GST number already exists.");
        }

        var account = new EvCompany();
        account.setCompanyName(request.companyName());
        account.setContactPersonName(request.contactPersonName());
        account.setWebsite(request.website());
        account.setDescription(request.description());
        account.setRegistrationNumber(registrationNumber);
        account.setGstNumber(gstNumber);
        account.setEmail(email);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setPhoneNumber(request.phoneNumber());
        account.setAddress(request.address());
        account.setCity(request.city());
        account.setState(request.state());
        account.setPostalCode(request.postalCode());
        if (request.country() != null && !request.country().isBlank()) {
            account.setCountry(request.country());
        }

        try {
            repository.saveAndFlush(account);
            events.registered(account.getCompanyId());
            return EvCompanyMapper.toResponse(account);
        } catch (DataIntegrityViolationException failure) {
            throw DuplicateAccountException.translateOnInsert(failure);
        }
    }

    private static String optionalIdentifier(String identifier) {
        return identifier == null || identifier.isBlank() ? null : identifier.strip();
    }
}
