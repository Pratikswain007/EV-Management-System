package com.evms.Ev.managment.System.admin.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.company.mapper.EvCompanyMapper;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;

@Service
@Transactional(readOnly = true)
public class AdminCompanyService {
    private final NotificationEvents events;

    private final EvCompanyRepository companies;

    public AdminCompanyService(NotificationEvents events, EvCompanyRepository companies) {
        this.events = events;
        this.companies = companies;
    }

    public Page<EvCompanyResponse> list(AccountStatus status, VerificationStatus verificationStatus, Pageable pageable) {
        Page<EvCompany> results;
        if (status != null && verificationStatus != null) {
            results = companies.findByStatusAndVerificationStatus(status, verificationStatus, pageable);
        } else if (status != null) {
            results = companies.findByStatus(status, pageable);
        } else if (verificationStatus != null) {
            results = companies.findByVerificationStatus(verificationStatus, pageable);
        } else {
            results = companies.findAll(pageable);
        }
        return results.map(EvCompanyMapper::toResponse);
    }

    public EvCompanyResponse getCompany(long id) {
        return companies.findById(id)
                .map(EvCompanyMapper::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found."));
    }

    @Transactional
    public EvCompanyResponse verify(long id) {
        return changeVerification(id, VerificationStatus.PENDING, VerificationStatus.VERIFIED);
    }

    @Transactional
    public EvCompanyResponse reject(long id) {
        return changeVerification(id, VerificationStatus.PENDING, VerificationStatus.REJECTED);
    }

    @Transactional
    public EvCompanyResponse suspend(long id) {
        return changeVerification(id, VerificationStatus.VERIFIED, VerificationStatus.SUSPENDED);
    }

    private EvCompanyResponse changeVerification(long id, VerificationStatus expected, VerificationStatus target) {
        // Check the state under the lock so a stale review cannot overwrite a competing decision.
        var company = companies.findLockedByCompanyId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found."));
        if (company.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Company account must be active.");
        }
        if (company.getVerificationStatus() == target) {
            return EvCompanyMapper.toResponse(company);
        }
        if (company.getVerificationStatus() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot change company verification from " + company.getVerificationStatus() + " to " + target + ".");
        }
        company.setVerificationStatus(target);
        events.record("EV_COMPANY:" + company.getCompanyId(), "VERIFICATION_" + target, "COMPANY", company.getCompanyId());
        companies.flush();
        return EvCompanyMapper.toResponse(company);
    }
}
