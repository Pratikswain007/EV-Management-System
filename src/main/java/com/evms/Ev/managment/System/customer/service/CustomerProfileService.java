package com.evms.Ev.managment.System.customer.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.profile.ChangePasswordRequest;
import com.evms.Ev.managment.System.common.profile.PasswordChangeService;
import com.evms.Ev.managment.System.customer.dto.CustomerProfileRequest;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.customer.mapper.CustomerMapper;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;

@Service
public class CustomerProfileService {

    private final CustomerRepository repository;
    private final PasswordChangeService passwords;

    public CustomerProfileService(CustomerRepository repository, PasswordChangeService passwords) {
        this.repository = repository;
        this.passwords = passwords;
    }

    @Transactional(readOnly = true)
    public CustomerResponse getProfile(long id) {
        var account = repository.findByCustomerIdAndStatus(id, AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return CustomerMapper.toResponse(account);
    }

    @Transactional
    public CustomerResponse updateProfile(long id, CustomerProfileRequest request) {
        var account = lockAccount(id);
        if (!request.phoneNumber().equals(account.getPhoneNumber())) {
            account.setPhoneVerified(false);
        }
        account.setFirstName(request.firstName());
        account.setLastName(request.lastName());
        account.setPhoneNumber(request.phoneNumber());
        account.setAddress(request.address());
        account.setCity(request.city());
        account.setState(request.state());
        account.setCountry(request.country());
        account.setPostalCode(request.postalCode());
        repository.flush();
        return CustomerMapper.toResponse(account);
    }

    @Transactional
    public void changePassword(long id, ChangePasswordRequest request) {
        var account = lockAccount(id);
        account.setPasswordHash(passwords.encodeNewPassword(request, account.getPasswordHash()));
    }

    private Customer lockAccount(long id) {
        return repository.findLockedByCustomerIdAndStatus(id, AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
