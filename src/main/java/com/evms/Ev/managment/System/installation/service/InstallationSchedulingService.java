package com.evms.Ev.managment.System.installation.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.dto.CreateTechnicianRequest;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.ScheduleRequest;
import com.evms.Ev.managment.System.installation.dto.TechnicianResponse;
import com.evms.Ev.managment.System.installation.entity.InstallationAttempt;
import com.evms.Ev.managment.System.installation.enums.AttemptOutcome;
import com.evms.Ev.managment.System.installation.repository.InstallationAttemptRepository;
import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.entity.InstallationTechnician;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.enums.QuotationStatus;
import com.evms.Ev.managment.System.installation.mapper.InstallationRequestMapper;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;
import com.evms.Ev.managment.System.installation.repository.TechnicianRepository;

@Service
@Transactional(readOnly = true)
public class InstallationSchedulingService {
    private final com.evms.Ev.managment.System.technician.TechnicianJobs jobs;
    private final NotificationEvents events;

    private final CompanyInstallationAccess access;
    private final InstallationRequestRepository requests;
    private final TechnicianRepository technicians;
    private final InstallationAttemptRepository attempts;

    public InstallationSchedulingService(com.evms.Ev.managment.System.technician.TechnicianJobs jobs,
            NotificationEvents events, CompanyInstallationAccess access,
            InstallationRequestRepository requests, TechnicianRepository technicians, InstallationAttemptRepository attempts) {
        this.jobs = jobs;
        this.events = events;
        this.attempts = attempts;
        this.access = access;
        this.requests = requests;
        this.technicians = technicians;
    }

    public Page<InstallationRequestResponse> calendar(long companyId, OffsetDateTime from, OffsetDateTime to,
            Pageable pageable) {
        var start = utc(from);
        var end = utc(to);
        validateWindow(start, end);
        return requests.calendar(companyId, start, end, pageable).map(InstallationRequestMapper::toResponse);
    }

    @Transactional
    public InstallationRequestResponse schedule(long companyId, long id, ScheduleRequest input) {
        return book(companyId, id, input, null);
    }

    @Transactional
    public InstallationRequestResponse reschedule(long companyId, long id, ScheduleRequest input, int attemptNumber) {
        return book(companyId, id, input, attemptNumber);
    }

    private InstallationRequestResponse book(long companyId, long id, ScheduleRequest input, Integer previousAttempt) {
        var start = utc(input.startsAt());
        var end = utc(input.endsAt());
        validateWindow(start, end);
        var request = access.lockAssignedRequest(companyId, id);
        boolean sameWindow = start.equals(request.getStartsAtUtc()) && end.equals(request.getEndsAtUtc());
        if (previousAttempt != null) {
            if (sameWindow && request.getAttemptNumber() == previousAttempt + 1) {
                return InstallationRequestMapper.toResponse(request);
            }
            if (request.getAttemptNumber() != previousAttempt || (request.getStatus() != InstallationStatus.MISSED
                    && request.getStatus() != InstallationStatus.FAILED)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Select the latest missed or failed visit.");
            }
        } else if (sameWindow) {
            return InstallationRequestMapper.toResponse(request);
        } else if (request.getStatus() == InstallationStatus.SCHEDULED) {
            requireUpcoming(request);
        } else if (request.getStatus() != InstallationStatus.ACCEPTED || request.getQuotation() == null
                || request.getQuotation().getStatus() != QuotationStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Scheduling requires an approved quotation.");
        }
        if (!start.isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a future start time.");
        }
        if (request.getTechnician() != null) {
            requireAvailable(request.getTechnician(), id, start, end);
            jobs.offer(companyId,request.getTechnician().getTechnicianId(),"INSTALLATION",id,start,end);
        }
        if (request.getStatus() == InstallationStatus.SCHEDULED) {
            attempts.save(new InstallationAttempt(request, AttemptOutcome.RESCHEDULED,
                    LocalDateTime.now(ZoneOffset.UTC), null, null));
        }
        request.schedule(start, end);
        jobs.requireSurveyClosed(id);
        requests.flush();
        events.installation(request.getRequestId(), true, "SCHEDULE_UPDATED");
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse assign(long companyId, long id, long technicianId) {
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getTechnician() != null && request.getTechnician().getTechnicianId() == technicianId) {
            if (request.getStatus()==InstallationStatus.SCHEDULED && request.getStartsAtUtc().isAfter(LocalDateTime.now(ZoneOffset.UTC)))
                jobs.offer(companyId,technicianId,"INSTALLATION",id,request.getStartsAtUtc(),request.getEndsAtUtc());
            return InstallationRequestMapper.toResponse(request);
        }
        requireUpcoming(request);
        var technician = findTechnician(companyId, technicianId);
        requireAvailable(technician, id, request.getStartsAtUtc(), request.getEndsAtUtc());
        request.assignTechnician(technician);
        jobs.offer(companyId,technicianId,"INSTALLATION",id,request.getStartsAtUtc(),request.getEndsAtUtc());
        requests.flush();
        events.installation(request.getRequestId(), true, "TECHNICIAN_ASSIGNED");
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse unassign(long companyId, long id) {
        var request = access.lockAssignedRequest(companyId, id);
        requireUpcoming(request);
        if (request.getTechnician() != null) {
            request.assignTechnician(null);
            jobs.finish("INSTALLATION",id,"CANCELLED");
            requests.flush();
            events.installation(request.getRequestId(), true, "TECHNICIAN_UNASSIGNED");
        }
        return InstallationRequestMapper.toResponse(request);
    }

    public Page<TechnicianResponse> roster(long companyId, Pageable pageable) {
        return technicians.findByCompanyId(companyId, pageable).map(TechnicianResponse::from);
    }

    @Transactional
    public TechnicianResponse register(long companyId, CreateTechnicianRequest input) {
        access.lockVerifiedCompany(companyId);
        var code = input.employeeCode().toUpperCase(Locale.ROOT);
        if (technicians.existsByCompanyIdAndEmployeeCode(companyId, code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Employee code already exists in this company.");
        }
        var technician = new InstallationTechnician(companyId, code, input.displayName().strip());
        return TechnicianResponse.from(technicians.saveAndFlush(technician));
    }

    @Transactional
    public TechnicianResponse setActive(long companyId, long technicianId, boolean active) {
        access.lockVerifiedCompany(companyId);
        var technician = findTechnician(companyId, technicianId);
        var now = LocalDateTime.now(ZoneOffset.UTC);
        if (!active) jobs.requireIdle(technicianId);
        if (!active && (requests.countOpenVisits(technicianId, now) > 0
                || requests.countWarrantyOverlaps(technicianId, now, LocalDateTime.of(9999, 12, 31, 23, 59)) > 0)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Technician has ongoing or upcoming visits.");
        }
        technician.setActive(active);
        return TechnicianResponse.from(technician);
    }

    private InstallationTechnician findTechnician(long companyId, long technicianId) {
        return technicians.findByCompanyIdAndTechnicianId(companyId, technicianId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Technician not found."));
    }

    private void requireAvailable(InstallationTechnician technician, long requestId,
            LocalDateTime start, LocalDateTime end) {
        if (!technician.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Technician is inactive.");
        }
        if (requests.countOverlaps(technician.getTechnicianId(), requestId, start, end) > 0
                || requests.countWarrantyOverlaps(technician.getTechnicianId(), start, end) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Technician has an overlapping visit.");
        }
    }

    private static void requireUpcoming(InstallationRequest request) {
        if (request.getStatus() != InstallationStatus.SCHEDULED
                || !request.getStartsAtUtc().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Changes require an upcoming scheduled visit.");
        }
    }

    private static LocalDateTime utc(OffsetDateTime value) {
        if (value.getYear() < 999 || value.getYear() > 10000 || value.getNano() % 1000 != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid date with microsecond precision.");
        }
        return value.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static void validateWindow(LocalDateTime start, LocalDateTime end) {
        if (!start.isBefore(end) || start.getYear() < 1000 || end.getYear() > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid window with start before end.");
        }
    }
}
