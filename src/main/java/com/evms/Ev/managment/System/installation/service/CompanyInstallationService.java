package com.evms.Ev.managment.System.installation.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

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

    private final CompanyInstallationAccess access;
    private final InstallationRequestRepository requests;

    public CompanyInstallationService(CompanyInstallationAccess access, InstallationRequestRepository requests) {
        this.access = access;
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
                .orElseThrow(CompanyInstallationAccess::notFound);
    }

    @Transactional
    public InstallationRequestResponse accept(long companyId, long id) {
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getAcceptedAt() == null) {
            requirePending(request);
            request.accept();
            requests.flush();
        }
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse reject(long companyId, long id, String reason) {
        var request = access.lockAssignedRequest(companyId, id);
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
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getAcceptedAt() == null) {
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

    @Transactional
    public InstallationRequestResponse start(long companyId, long id) {
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getStatus() == InstallationStatus.IN_PROGRESS) {
            return InstallationRequestMapper.toResponse(request);
        }
        if (request.getStatus() != InstallationStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a scheduled installation can start.");
        }
        var technician = request.getTechnician();
        if (technician == null || !technician.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Assign an active technician before starting.");
        }
        if (requests.existsByTechnician_TechnicianIdAndStatus(
                technician.getTechnicianId(), InstallationStatus.IN_PROGRESS)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Technician is already working on an installation.");
        }
        request.start(nowUtc());
        requests.flush();
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse complete(long companyId, long id) {
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getStatus() == InstallationStatus.COMPLETED) {
            return InstallationRequestMapper.toResponse(request);
        }
        if (request.getStatus() != InstallationStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Start the installation before completing it.");
        }
        var now = nowUtc();
        if (now.isBefore(request.getStartedAtUtc())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Completion cannot precede the recorded start.");
        }
        request.complete(now);
        requests.flush();
        return InstallationRequestMapper.toResponse(request);
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static void requirePending(InstallationRequest request) {
        if (request.getStatus() != InstallationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending requests can be decided.");
        }
    }
}
