package com.evms.Ev.managment.System.installation.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.time.LocalDate;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;
import com.evms.Ev.managment.System.installation.dto.CreateInstallationRequest;
import com.evms.Ev.managment.System.installation.dto.InstallationAttemptResponse;
import com.evms.Ev.managment.System.installation.repository.InstallationAttemptRepository;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.entity.InstallationRequest;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.enums.QuotationStatus;
import com.evms.Ev.managment.System.installation.mapper.InstallationRequestMapper;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;

@Service
@Transactional(readOnly = true)
public class CustomerInstallationService {
    private final NotificationEvents events;

    private final CustomerRepository customers;
    private final EvCompanyRepository companies;
    private final InstallationRequestRepository requests;
    private final InstallationAttemptRepository attempts;

    public CustomerInstallationService(NotificationEvents events, CustomerRepository customers, EvCompanyRepository companies,
            InstallationRequestRepository requests, InstallationAttemptRepository attempts) {
        this.events = events;
        this.attempts = attempts;
        this.customers = customers;
        this.companies = companies;
        this.requests = requests;
    }

    public record Submission(InstallationRequestResponse request, boolean created) {
    }

    @Transactional
    public Submission create(long customerId, CreateInstallationRequest input, String key) {
        // Serialize this customer's submissions before looking up a potentially new key.
        var customer = lockActiveCustomer(customerId);
        if (key != null) {
            var previous = requests.findByCustomer_CustomerIdAndIdempotencyKey(customerId, key);
            if (previous.isPresent()) {
                var existing = previous.get();
                if (!input.equals(InstallationRequestMapper.originalSubmission(existing))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "This Idempotency-Key was used for a different installation request.");
                }
                return new Submission(InstallationRequestMapper.toResponse(existing), false);
            }
        }

        // A retry of a successful request remains valid after its preferred date passes.
        var date = input.preferredInstallationDate();
        if (date != null && (date.isBefore(LocalDate.now()) || date.getYear() > 9999)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose a preferred installation date from today through 9999-12-31.");
        }

        var company = companies.findLockedByCompanyId(input.companyId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found."));
        if (company.getStatus() != AccountStatus.ACTIVE
                || company.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The selected company is unavailable for installation requests.");
        }

        var request = InstallationRequestMapper.create(customer, company, input, key);
        requests.saveAndFlush(request);
        events.installation(request.getRequestId(), false, "REQUEST_CREATED");
        return new Submission(InstallationRequestMapper.toResponse(request), true);
    }

    public Page<InstallationAttemptResponse> history(long accountId, long id, Pageable pageable) {
        if (!requests.existsByRequestIdAndCustomer_CustomerId(id, accountId)) {
            throw CompanyInstallationAccess.notFound();
        }
        return attempts.findByRequestIdOrderByAttemptNumberDesc(id, pageable)
                .map(attempt -> InstallationAttemptResponse.from(attempt, false));
    }

    public Page<InstallationRequestResponse> list(long customerId, InstallationStatus status, Pageable pageable) {
        var page = status == null
                ? requests.findByCustomer_CustomerId(customerId, pageable)
                : requests.findByCustomer_CustomerIdAndStatus(customerId, status, pageable);
        return page.map(InstallationRequestMapper::toResponse);
    }

    public InstallationRequestResponse get(long customerId, long requestId) {
        return requests.findByRequestIdAndCustomer_CustomerId(requestId, customerId)
                .map(InstallationRequestMapper::toResponse)
                .orElseThrow(CustomerInstallationService::requestNotFound);
    }

    @Transactional
    public InstallationRequestResponse cancel(long customerId, long requestId, String reason) {
        var request = lockOwnedRequest(customerId, requestId);
        if (request.getStatus() == InstallationStatus.CANCELLED) {
            return InstallationRequestMapper.toResponse(request);
        }
        if (request.getStatus() != InstallationStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending requests can be cancelled.");
        }
        request.cancel(reason);
        requests.flush();
        events.installation(request.getRequestId(), false, "REQUEST_CANCELLED");
        return InstallationRequestMapper.toResponse(request);
    }

    @Transactional
    public InstallationRequestResponse approveQuotation(long customerId, long requestId) {
        return decideQuotation(customerId, requestId, QuotationStatus.APPROVED, null);
    }

    @Transactional
    public InstallationRequestResponse rejectQuotation(long customerId, long requestId, String reason) {
        return decideQuotation(customerId, requestId, QuotationStatus.REJECTED, reason);
    }

    private InstallationRequestResponse decideQuotation(long customerId, long requestId,
            QuotationStatus decision, String reason) {
        var request = lockOwnedRequest(customerId, requestId);
        var quote = request.getQuotation();
        if (quote == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This request has no quotation.");
        }
        if (quote.getStatus() == decision && Objects.equals(quote.getRejectionReason(), reason)) {
            return InstallationRequestMapper.toResponse(request);
        }
        if (quote.getStatus() != QuotationStatus.ISSUED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This quotation has already been decided.");
        }
        if (decision == QuotationStatus.APPROVED) {
            quote.approve();
        } else {
            quote.reject(reason);
        }
        requests.flush();
        events.installation(request.getRequestId(), false, "QUOTATION_" + decision);
        return InstallationRequestMapper.toResponse(request);
    }

    private InstallationRequest lockOwnedRequest(long customerId, long requestId) {
        lockActiveCustomer(customerId);
        return requests.findLockedByRequestIdAndCustomer_CustomerId(requestId, customerId)
                .orElseThrow(CustomerInstallationService::requestNotFound);
    }

    private Customer lockActiveCustomer(long customerId) {
        return customers.findLockedByCustomerIdAndStatus(customerId, AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private static ResponseStatusException requestNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Installation request not found.");
    }
}
