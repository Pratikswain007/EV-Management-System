package com.evms.Ev.managment.System.installation.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.dto.AttemptRequest;
import com.evms.Ev.managment.System.installation.entity.InstallationAttempt;
import com.evms.Ev.managment.System.installation.enums.AttemptOutcome;
import com.evms.Ev.managment.System.installation.repository.InstallationAttemptRepository;
import com.evms.Ev.managment.System.installation.dto.InstallationAttemptResponse;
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
    private final com.evms.Ev.managment.System.technician.TechnicianJobs jobs;
    private final NotificationEvents events;

    private final CompanyInstallationAccess access;
    private final InstallationRequestRepository requests;

    private final InstallationAttemptRepository attempts;

    public CompanyInstallationService(NotificationEvents events, CompanyInstallationAccess access, InstallationRequestRepository requests,
            InstallationAttemptRepository attempts, com.evms.Ev.managment.System.technician.TechnicianJobs jobs) {
        this.jobs = jobs;
        this.events = events;
        this.attempts = attempts;
        this.access = access;
        this.requests = requests;
    }

    public Page<InstallationAttemptResponse> history(long accountId, long id, Pageable pageable) {
        if (!requests.existsByRequestIdAndCompany_CompanyId(id, accountId)) {
            throw CompanyInstallationAccess.notFound();
        }
        return attempts.findByRequestIdOrderByAttemptNumberDesc(id, pageable)
                .map(attempt -> InstallationAttemptResponse.from(attempt, true));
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
            events.installation(request.getRequestId(), true, "INSTALLATION_ACCEPTED");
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
            events.installation(request.getRequestId(), true, "INSTALLATION_REJECTED");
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
            events.installation(request.getRequestId(), true, "QUOTATION_ISSUED");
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
        jobs.startAssigned("INSTALLATION",id,technician.getTechnicianId());
        request.start(nowUtc());
        requests.flush();
        events.installation(request.getRequestId(), true, "INSTALLATION_STARTED");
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
        attempts.save(new InstallationAttempt(request, AttemptOutcome.COMPLETED, now, null, null));
        request.complete(now);
        jobs.finish("INSTALLATION",id,"COMPLETED");
        requests.flush();
        events.installation(request.getRequestId(), true, "INSTALLATION_COMPLETED");
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse missed(long companyId, long id, AttemptRequest<AttemptRequest.MissedReason> input) {
        return closeVisit(access.lockAssignedRequest(companyId, id), input, AttemptOutcome.MISSED);
    }

    @Transactional
    public InstallationRequestResponse fail(long companyId, long id, AttemptRequest<AttemptRequest.FailureReason> input) {
        return closeVisit(access.lockAssignedRequest(companyId, id), input, AttemptOutcome.FAILED);
    }

    private InstallationRequestResponse closeVisit(InstallationRequest request, AttemptRequest<?> input,
            AttemptOutcome outcome) {
        if (input.attemptNumber() != request.getAttemptNumber()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The visit has changed.");
        }
        var reason = input.reason().name();
        var remarks = input.remarks() == null ? null : input.remarks().strip();
        boolean missed = outcome == AttemptOutcome.MISSED;
        var target = missed ? InstallationStatus.MISSED : InstallationStatus.FAILED;
        if (request.getStatus() == target) {
            attempts.findByRequestIdAndAttemptNumber(request.getRequestId(), input.attemptNumber())
                    .filter(a -> reason.equals(a.getReasonCode()) && Objects.equals(remarks, a.getRemarks()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Visit already closed."));
            return InstallationRequestMapper.toResponse(request);
        }
        var now = nowUtc();
        var required = missed ? InstallationStatus.SCHEDULED : InstallationStatus.IN_PROGRESS;
        if (request.getStatus() != required || now.isBefore(missed ? request.getStartsAtUtc() : request.getStartedAtUtc())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, missed
                    ? "A scheduled visit must be due before it can be missed." : "Start work before reporting failure.");
        }
        attempts.save(new InstallationAttempt(request, outcome, now, reason, remarks));
        request.closeUnsuccessfulVisit(target);
        jobs.finish("INSTALLATION",request.getRequestId(),target.name());
        requests.flush();
        events.installation(request.getRequestId(), true, "INSTALLATION_" + outcome);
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
