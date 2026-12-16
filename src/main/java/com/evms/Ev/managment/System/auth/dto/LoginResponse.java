package com.evms.Ev.managment.System.auth.dto;

import com.evms.Ev.managment.System.common.enums.AccountType;

public record LoginResponse(String accessToken, String tokenType, long expiresIn,
        Long accountId, AccountType accountType, String email) {

    @Override
    public String toString() {
        return "LoginResponse[redacted]";
    }
}
