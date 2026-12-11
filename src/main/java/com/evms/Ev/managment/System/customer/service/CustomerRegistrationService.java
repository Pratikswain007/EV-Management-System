package com.evms.Ev.managment.System.customer.service;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.evms.Ev.managment.System.common.registration.DuplicateAccountException;
import com.evms.Ev.managment.System.customer.dto.CustomerRegistrationRequest;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.customer.mapper.CustomerMapper;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@Service
@Validated
public class CustomerRegistrationService {

    private final CustomerRepository repository;
    private final PasswordEncoder passwordEncoder;

    public CustomerRegistrationService(CustomerRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public CustomerResponse register(@NotNull @Valid CustomerRegistrationRequest request) {
        String email = request.email().toLowerCase(Locale.ROOT);
        if (repository.existsByEmail(email)) {
            throw new DuplicateAccountException("An account with that email already exists.");
        }

        var account = new Customer();
        account.setFirstName(request.firstName());
        account.setLastName(request.lastName());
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
            return CustomerMapper.toResponse(repository.saveAndFlush(account));
        } catch (DataIntegrityViolationException failure) {
            throw DuplicateAccountException.translateOnInsert(failure);
        }
    }
}
