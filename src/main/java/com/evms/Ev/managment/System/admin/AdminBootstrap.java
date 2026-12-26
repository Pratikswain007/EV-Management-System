package com.evms.Ev.managment.System.admin;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.evms.Ev.managment.System.admin.entity.Admin;
import com.evms.Ev.managment.System.admin.repository.AdminRepository;
import com.evms.Ev.managment.System.common.enums.AccountStatus;

import org.springframework.boot.context.event.ApplicationReadyEvent;

@Component
@EnableConfigurationProperties(AdminBootstrapProperties.class)
public class AdminBootstrap {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AdminRepository admins;
    private final PasswordEncoder passwords;
    private final AdminBootstrapProperties properties;

    public AdminBootstrap(AdminRepository admins, PasswordEncoder passwords,
            AdminBootstrapProperties properties) {
        this.admins = admins;
        this.passwords = passwords;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void createConfiguredAdmin() {
        if (!properties.configured()) {
            log.info("Admin bootstrap skipped because ADMIN_EMAIL or ADMIN_PASSWORD is not configured.");
            return;
        }

        String email = properties.email().strip().toLowerCase(Locale.ROOT);
        if (admins.existsByEmail(email)) {
            log.info("Admin bootstrap skipped because the configured admin email already exists.");
            return;
        }

        Admin admin = new Admin();
        admin.setFullName(properties.fullName() == null || properties.fullName().isBlank()
                ? "System Administrator" : properties.fullName().strip());
        admin.setEmail(email);
        admin.setPasswordHash(passwords.encode(properties.password()));
        admin.setStatus(AccountStatus.ACTIVE);
        admins.save(admin);
        log.info("Configured admin account created successfully.");
    }
}
