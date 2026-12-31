package com.evms.Ev.managment.System.security;

import java.util.ArrayList;
import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.evms.Ev.managment.System.admin.repository.AdminRepository;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.AccountType;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;
import com.evms.Ev.managment.System.customer.repository.CustomerRepository;

@Component
public class AccountTokenConverter implements Converter<Jwt, JwtAuthenticationToken> {

    private final CustomerRepository customers;
    private final EvCompanyRepository companies;
    private final AdminRepository admins;
    private final org.springframework.jdbc.core.simple.JdbcClient db;

    public AccountTokenConverter(CustomerRepository customers, EvCompanyRepository companies, AdminRepository admins,
            org.springframework.jdbc.core.simple.JdbcClient db) {
        this.db = db;
        this.customers = customers;
        this.companies = companies;
        this.admins = admins;
    }

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        if (!(jwt.getClaim("accountType") instanceof String name)
                || !(jwt.getClaim("accountId") instanceof Number id)
                || !(name + ":" + id.longValue()).equals(jwt.getSubject())
                || !List.of(name).equals(jwt.getClaim("roles"))) {
            throw invalidToken();
        }
        AccountType type;
        try {
            type = AccountType.valueOf(name);
        } catch (IllegalArgumentException exception) {
            throw invalidToken();
        }

        // Reload account status so suspension takes effect even for an unexpired token.
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + type.name()));
        switch (type) {
            case TECHNICIAN -> db.sql("SELECT technician_id FROM active_technician_accounts WHERE technician_id=?")
                    .param(id.longValue()).query(Long.class).optional().orElseThrow(this::invalidToken);
            case CUSTOMER -> customers.findByCustomerIdAndStatus(id.longValue(), AccountStatus.ACTIVE)
                    .orElseThrow(this::invalidToken);
            case ADMIN -> admins.findByAdminIdAndStatus(id.longValue(), AccountStatus.ACTIVE)
                    .orElseThrow(this::invalidToken);
            case EV_COMPANY -> {
                var company = companies.findByCompanyIdAndStatus(id.longValue(), AccountStatus.ACTIVE)
                        .orElseThrow(this::invalidToken);
                if (company.getVerificationStatus() == VerificationStatus.SUSPENDED) {
                    throw invalidToken();
                }
                if (company.getVerificationStatus() == VerificationStatus.VERIFIED) {
                    authorities.add(new SimpleGrantedAuthority("COMPANY_VERIFIED"));
                }
            }
        }
        return new JwtAuthenticationToken(jwt, authorities);
    }

    private InvalidBearerTokenException invalidToken() {
        return new InvalidBearerTokenException("Invalid access token.");
    }
}
