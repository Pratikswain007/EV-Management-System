package com.evms.Ev.managment.System;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.evms.Ev.managment.System.admin.entity.Admin;
import com.evms.Ev.managment.System.admin.mapper.AdminMapper;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.dto.EvCompanyRegistrationRequest;
import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.company.mapper.EvCompanyMapper;
import com.evms.Ev.managment.System.customer.dto.CustomerRegistrationRequest;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.customer.mapper.CustomerMapper;

import jakarta.validation.Validation;
import tools.jackson.databind.json.JsonMapper;

class AccountDtoTest {

    @Test
    void validatesCustomerRegistrationAndRedactsPasswordFromToString() {
        var valid = new CustomerRegistrationRequest(
                "Asha", null, "asha@example.test", "test-password", "5550100",
                null, null, null, null, null);
        var invalid = new CustomerRegistrationRequest(
                " ", null, "invalid-email", "short", null,
                null, null, null, null, null);

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(valid)).isEmpty();
            assertThat(validator.validate(invalid))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("firstName", "email", "password", "phoneNumber");
        }
        assertThat(valid.toString()).doesNotContain(valid.password());
    }

    @Test
    void validatesCompanyIdentifiersWhenPresent() {
        var valid = new EvCompanyRegistrationRequest(
                "EV Company", null, null, "company@example.test", "test-password", "5550101",
                null, null, null, null, null, null, null, null);
        var invalid = new EvCompanyRegistrationRequest(
                "EV Company", "R".repeat(101), "G".repeat(16), "company@example.test",
                "test-password", "5550101", null, null, null, null, null, null, null, null);

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(valid)).isEmpty();
            assertThat(validator.validate(invalid))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("registrationNumber", "gstNumber");
        }
        assertThat(valid.toString()).doesNotContain(valid.password());
    }

    @Test
    void mapsAllAccountTypesWithoutSerializingPasswordHashes() {
        var customer = new Customer();
        customer.setCustomerId(1L);
        customer.setFirstName("Asha");
        customer.setEmailVerified(true);
        customer.setPasswordHash("dummy-customer-hash");

        var company = new EvCompany();
        company.setCompanyId(2L);
        company.setCompanyName("EV Company");
        company.setVerificationStatus(VerificationStatus.VERIFIED);
        company.setPasswordHash("dummy-company-hash");

        var admin = new Admin();
        admin.setAdminId(3L);
        admin.setFullName("Test Admin");
        admin.setStatus(AccountStatus.SUSPENDED);
        admin.setPasswordHash("dummy-admin-hash");

        var customerResponse = CustomerMapper.toResponse(customer);
        var companyResponse = EvCompanyMapper.toResponse(company);
        var adminResponse = AdminMapper.toResponse(admin);
        assertThat(customerResponse.customerId()).isEqualTo(1L);
        assertThat(customerResponse.firstName()).isEqualTo("Asha");
        assertThat(customerResponse.emailVerified()).isTrue();
        assertThat(companyResponse.companyId()).isEqualTo(2L);
        assertThat(companyResponse.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(adminResponse.adminId()).isEqualTo(3L);
        assertThat(adminResponse.status()).isEqualTo(AccountStatus.SUSPENDED);

        var json = JsonMapper.builder().build();
        assertThat(json.writeValueAsString(customerResponse)).doesNotContain("passwordHash", "dummy-customer-hash");
        assertThat(json.writeValueAsString(companyResponse)).doesNotContain("passwordHash", "dummy-company-hash");
        assertThat(json.writeValueAsString(adminResponse)).doesNotContain("passwordHash", "dummy-admin-hash");
    }
}
