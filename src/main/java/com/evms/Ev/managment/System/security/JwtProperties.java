package com.evms.Ev.managment.System.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

@ConfigurationProperties("security.jwt")
@Validated
public record JwtProperties(@NotBlank String secret, @NotBlank String issuer,
        @Positive @Max(86400) long expirationSeconds) {

    @Override
    public String toString() {
        return "JwtProperties[redacted]";
    }
}
