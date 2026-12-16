package com.evms.Ev.managment.System.admin.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.mapper.CustomerMapper;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;

@Service
public class AdminCustomerService {

    private final CustomerRepository customers;

    public AdminCustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(AccountStatus status, Pageable pageable) {
        var results = status == null ? customers.findAll(pageable) : customers.findByStatus(status, pageable);
        return results.map(CustomerMapper::toResponse);
    }

    @Transactional
    public CustomerResponse suspend(long id) {
        return changeStatus(id, AccountStatus.ACTIVE, AccountStatus.SUSPENDED);
    }

    @Transactional
    public CustomerResponse activate(long id) {
        return changeStatus(id, AccountStatus.SUSPENDED, AccountStatus.ACTIVE);
    }

    private CustomerResponse changeStatus(long id, AccountStatus expected, AccountStatus target) {
        var customer = customers.findLockedByCustomerId(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found."));
        if (customer.getStatus() == target) {
            return CustomerMapper.toResponse(customer);
        }
        if (customer.getStatus() != expected) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot change customer status from " + customer.getStatus() + " to " + target + ".");
        }
        customer.setStatus(target);
        customers.flush();
        return CustomerMapper.toResponse(customer);
    }
}
