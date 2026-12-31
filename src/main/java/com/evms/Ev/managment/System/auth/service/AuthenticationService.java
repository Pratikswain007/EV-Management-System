package com.evms.Ev.managment.System.auth.service;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.evms.Ev.managment.System.admin.repository.AdminRepository;
import com.evms.Ev.managment.System.auth.dto.LoginRequest;
import com.evms.Ev.managment.System.auth.dto.LoginResponse;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.AccountType;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;
import com.evms.Ev.managment.System.security.JwtService;

@Service
public class AuthenticationService {

    private final CustomerRepository customers;
    private final EvCompanyRepository companies;
    private final AdminRepository admins;
    private final PasswordEncoder passwords;
    private final JwtService tokens;
    private final String missingAccountHash;
    private final org.springframework.jdbc.core.simple.JdbcClient db;

    public AuthenticationService(CustomerRepository customers, EvCompanyRepository companies,
            AdminRepository admins, PasswordEncoder passwords, JwtService tokens,
            org.springframework.jdbc.core.simple.JdbcClient db) {
        this.db = db;
        this.customers = customers;
        this.companies = companies;
        this.admins = admins;
        this.passwords = passwords;
        this.tokens = tokens;
        this.missingAccountHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResponse login(AccountType type, LoginRequest request) {
        String email = request.email().toLowerCase(Locale.ROOT);
        return switch (type) {
            case TECHNICIAN -> {
                record Credentials(long technicianId, String passwordHash) {}
                var account = db.sql("SELECT technician_id,password_hash FROM active_technician_accounts WHERE email=?")
                        .param(email).query(Credentials.class).optional().orElseThrow(() -> unknownAccount(request));
                verify(request, account.passwordHash(), AccountStatus.ACTIVE);
                yield tokens.issue(type, account.technicianId(), email);
            }
            case CUSTOMER -> {
                var customer = customers.findByEmail(email).orElseThrow(() -> unknownAccount(request));
                verify(request, customer.getPasswordHash(), customer.getStatus());
                customer.setLastLoginAt(LocalDateTime.now());
                yield tokens.issue(type, customer.getCustomerId(), customer.getEmail());
            }
            case EV_COMPANY -> {
                var company = companies.findByEmail(email).orElseThrow(() -> unknownAccount(request));
                verify(request, company.getPasswordHash(), company.getStatus());
                if (company.getVerificationStatus() == VerificationStatus.SUSPENDED) {
                    throw invalidCredentials();
                }
                company.setLastLoginAt(LocalDateTime.now());
                yield tokens.issue(type, company.getCompanyId(), company.getEmail());
            }
            case ADMIN -> {
                var admin = admins.findByEmail(email).orElseThrow(() -> unknownAccount(request));
                verify(request, admin.getPasswordHash(), admin.getStatus());
                admin.setLastLoginAt(LocalDateTime.now());
                yield tokens.issue(type, admin.getAdminId(), admin.getEmail());
            }
        };
    }

    private void verify(LoginRequest request, String hash, AccountStatus status) {
        if (!passwords.matches(request.password(), hash) || status != AccountStatus.ACTIVE) {
            throw invalidCredentials();
        }
    }

    private BadCredentialsException unknownAccount(LoginRequest request) {
        // Perform the same password hashing work for an unknown email.
        passwords.matches(request.password(), missingAccountHash);
        return invalidCredentials();
    }

    private BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid email or password.");
    }
}
