package com.evms.Ev.managment.System.admin.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.admin.service.AdminCompanyService;
import com.evms.Ev.managment.System.admin.service.AdminCustomerService;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;

import jakarta.validation.constraints.Positive;

@RestController
@RequestMapping("/api/admins")
public class AdminAccountController {

    private static final Sort COMPANY_ORDER = Sort.by("createdAt", "companyId").descending();
    private static final Sort CUSTOMER_ORDER = Sort.by("createdAt", "customerId").descending();

    private final AdminCompanyService companies;
    private final AdminCustomerService customers;

    public AdminAccountController(AdminCompanyService companies, AdminCustomerService customers) {
        this.companies = companies;
        this.customers = customers;
    }

    @GetMapping("/companies")
    public PagedModel<EvCompanyResponse> listCompanies(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) VerificationStatus verificationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(companies.list(status, verificationStatus, pageRequest(page, size, COMPANY_ORDER)));
    }

    @GetMapping("/companies/pending")
    public PagedModel<EvCompanyResponse> listPendingCompanies(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var queue = pageRequest(page, size, COMPANY_ORDER.ascending());
        return new PagedModel<>(companies.list(AccountStatus.ACTIVE, VerificationStatus.PENDING, queue));
    }

    @GetMapping("/companies/{id}")
    public EvCompanyResponse getCompany(@PathVariable @Positive long id) {
        return companies.getCompany(id);
    }

    @PatchMapping("/companies/{id}/verify")
    public EvCompanyResponse verifyCompany(@PathVariable @Positive long id) {
        return companies.verify(id);
    }

    @PatchMapping("/companies/{id}/reject")
    public EvCompanyResponse rejectCompany(@PathVariable @Positive long id) {
        return companies.reject(id);
    }

    @PatchMapping("/companies/{id}/suspend")
    public EvCompanyResponse suspendCompany(@PathVariable @Positive long id) {
        return companies.suspend(id);
    }

    @GetMapping("/customers")
    public PagedModel<CustomerResponse> listCustomers(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(customers.list(status, pageRequest(page, size, CUSTOMER_ORDER)));
    }

    @PatchMapping("/customers/{id}/suspend")
    public CustomerResponse suspendCustomer(@PathVariable @Positive long id) {
        return customers.suspend(id);
    }

    @PatchMapping("/customers/{id}/activate")
    public CustomerResponse activateCustomer(@PathVariable @Positive long id) {
        return customers.activate(id);
    }

    private PageRequest pageRequest(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page must be zero or greater and size must be between 1 and 100.");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page offset exceeds the supported range.");
        }
        return PageRequest.of(page, size, sort);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail accountError(ResponseStatusException exception) {
        return exception.getBody();
    }
}
