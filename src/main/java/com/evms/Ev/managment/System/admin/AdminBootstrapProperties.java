package com.evms.Ev.managment.System.admin;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("security.admin")
public record AdminBootstrapProperties(String email, String password, String fullName) {
    public boolean configured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
