package com.evms.Ev.managment.System.common.profile;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordChangeService {

    private final PasswordEncoder encoder;

    public PasswordChangeService(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    public String encodeNewPassword(ChangePasswordRequest request, String storedHash) {
        if (!encoder.matches(request.currentPassword(), storedHash)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Current password is incorrect.");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different password.");
        }
        return encoder.encode(request.newPassword());
    }
}
