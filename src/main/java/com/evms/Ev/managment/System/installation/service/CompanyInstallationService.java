package com.evms.Ev.managment.System.installation.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.QuotationRequest;
import com.evms.Ev.managment.System.installation.entity.InstallationQuotation;
import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.mapper.InstallationRequestMapper;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;

@Service
@Transactional(readOnly = true)
public class CompanyInstallationService {

    private final EvCompanyRepository companies;
    private final InstallationRequestRepository requests;

    public CompanyInstallationService(EvCompanyRepository companies, InstallationRequestRepository requests) {
        this.companies = companies;
        this.requests = requests;
    }

    public Page<InstallationRequestResponse> list(long companyId, InstallationStatus status, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page offset exceeds the supported range.");
        }
        var results = status == null
                ? requests.findByCompany_CompanyId(companyId, pageable)
                : requests.findByCompany_CompanyIdAndStatus(companyId, status, pageable);
        return results.map(InstallationRequestMapper::toResponse);
    }

    public InstallationRequestResponse get(long companyId, long id) {
        return requests.findByRequestIdAndCompany_CompanyId(id, companyId)
                .map(InstallationRequestMapper::toResponse)
                .orElseThrow(CompanyInstallationService::notFound);
    }

    @Transactional
    public InstallationRequestResponse accept(long companyId, long id) {
        var request = lockAssignedRequest(companyId, id);
        if (request.getStatus() != InstallationStatus.ACCEPTED) {
            requirePending(request);
            request.accept();
            requests.flush();
        }
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse reject(long companyId, long id, String reason) {
        var request = lockAssignedRequest(companyId, id);
        if (request.getStatus() != InstallationStatus.REJECTED || !reason.equals(request.getRejectionReason())) {
            requirePending(request);
            request.reject(reason);
            requests.flush();
        }
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse issueQuotation(long companyId, long id, QuotationRequest input) {
        if (input.equipmentCost().add(input.labourCost()).signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Equipment or labour must have a positive cost.");
        }
        var request = lockAssignedRequest(companyId, id);
        if (request.getStatus() != InstallationStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Accept the request before issuing a quotation.");
        }
        var proposed = new InstallationQuotation(input.equipmentCost(), input.labourCost(), input.taxAmount());
        if (request.getQuotation() == null) {
            request.issueQuotation(proposed);
            requests.flush();
        } else if (!request.getQuotation().hasSamePrices(proposed)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An issued quotation cannot be replaced.");
        }
        return InstallationRequestMapper.toResponse(request);
    }

    private InstallationRequest lockAssignedRequest(long companyId, long id) {
        // Serialize eligibility checks with administrator suspension before locking the request.
        companies.findLockedByCompanyIdAndStatus(companyId, AccountStatus.ACTIVE)
                .filter(company -> company.getVerificationStatus() == VerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return requests.findLockedByRequestIdAndCompany_CompanyId(id, companyId)
                .orElseThrow(CompanyInstallationService::notFound);
    }

    private static void requirePending(InstallationRequest request) {
        if (request.getStatus() != InstallationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending requests can be decided.");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Installation request not found.");
    }
}
