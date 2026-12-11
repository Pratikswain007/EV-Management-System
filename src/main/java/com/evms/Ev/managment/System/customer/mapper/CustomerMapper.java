package com.evms.Ev.managment.System.customer.mapper;

import com.evms.Ev.managment.System.customer.dto.CustomerResponse;
import com.evms.Ev.managment.System.customer.entity.Customer;

public final class CustomerMapper {

    private CustomerMapper() {
    }

    public static CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getCustomerId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getEmail(),
                customer.getPhoneNumber(),
                customer.getAddress(),
                customer.getCity(),
                customer.getState(),
                customer.getCountry(),
                customer.getPostalCode(),
                customer.getStatus(),
                customer.isEmailVerified(),
                customer.isPhoneVerified(),
                customer.getLastLoginAt(),
                customer.getCreatedAt(),
                customer.getUpdatedAt());
    }
}
