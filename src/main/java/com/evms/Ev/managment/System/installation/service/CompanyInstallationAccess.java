package com.evms.Ev.managment.System.installation.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;
import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class CompanyInstallationAccess {

    private final EvCompanyRepository companies;
    private final InstallationRequestRepository requests;

    CompanyInstallationAccess(EvCompanyRepository companies, InstallationRequestRepository requests) {
        this.companies = companies;
        this.requests = requests;
    }

    // All roster and calendar writes take this lock first, including writes on different requests.
    public void lockVerifiedCompany(long companyId) {
        companies.findLockedByCompanyIdAndStatus(companyId, AccountStatus.ACTIVE)
                .filter(company -> company.getVerificationStatus() == VerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    public InstallationRequest lockAssignedRequest(long companyId, long requestId) {
        lockVerifiedCompany(companyId);
        return requests.findLockedByRequestIdAndCompany_CompanyId(requestId, companyId)
                .orElseThrow(CompanyInstallationAccess::notFound);
    }

    static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Installation request not found.");
    }
}
