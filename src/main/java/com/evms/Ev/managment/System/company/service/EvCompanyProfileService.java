package com.evms.Ev.managment.System.company.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.common.profile.ChangePasswordRequest;
import com.evms.Ev.managment.System.common.profile.PasswordChangeService;
import com.evms.Ev.managment.System.company.dto.EvCompanyProfileRequest;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.company.mapper.EvCompanyMapper;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;

@Service
public class EvCompanyProfileService {

    private final EvCompanyRepository repository;
    private final PasswordChangeService passwords;

    public EvCompanyProfileService(EvCompanyRepository repository, PasswordChangeService passwords) {
        this.repository = repository;
        this.passwords = passwords;
    }

    @Transactional(readOnly = true)
    public EvCompanyResponse getProfile(long id) {
        var account = repository.findByCompanyIdAndStatus(id, AccountStatus.ACTIVE)
                .filter(company -> company.getVerificationStatus() != VerificationStatus.SUSPENDED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return EvCompanyMapper.toResponse(account);
    }

    @Transactional
    public EvCompanyResponse updateProfile(long id, EvCompanyProfileRequest request) {
        var account = lockAccount(id);
        if (!request.phoneNumber().equals(account.getPhoneNumber())) {
            account.setPhoneVerified(false);
        }
        account.setContactPersonName(request.contactPersonName());
        account.setWebsite(request.website());
        account.setDescription(request.description());
        account.setPhoneNumber(request.phoneNumber());
        account.setAddress(request.address());
        account.setCity(request.city());
        account.setState(request.state());
        account.setCountry(request.country());
        account.setPostalCode(request.postalCode());
        repository.flush();
        return EvCompanyMapper.toResponse(account);
    }

    @Transactional
    public void changePassword(long id, ChangePasswordRequest request) {
        var account = lockAccount(id);
        account.setPasswordHash(passwords.encodeNewPassword(request, account.getPasswordHash()));
    }

    private EvCompany lockAccount(long id) {
        return repository.findLockedByCompanyIdAndStatus(id, AccountStatus.ACTIVE)
                .filter(company -> company.getVerificationStatus() != VerificationStatus.SUSPENDED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
