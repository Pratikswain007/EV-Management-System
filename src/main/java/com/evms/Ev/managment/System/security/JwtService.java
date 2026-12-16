package com.evms.Ev.managment.System.security;

import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.evms.Ev.managment.System.auth.dto.LoginResponse;
import com.evms.Ev.managment.System.common.enums.AccountType;

@Service
public class JwtService {

    private final JwtEncoder encoder;
    private final JwtProperties properties;

    public JwtService(JwtEncoder encoder, JwtProperties properties) {
        this.encoder = encoder;
        this.properties = properties;
    }

    public LoginResponse issue(AccountType type, Long id, String email) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(type.name() + ":" + id)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(properties.expirationSeconds()))
                .claim("accountId", id)
                .claim("accountType", type.name())
                .claim("roles", List.of(type.name()))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", properties.expirationSeconds(), id, type, email);
    }
}
