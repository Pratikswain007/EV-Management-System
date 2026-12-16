package com.evms.Ev.managment.System.admin.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.profile.ChangePasswordRequest;
import com.evms.Ev.managment.System.common.profile.PasswordChangeService;
import com.evms.Ev.managment.System.admin.dto.AdminResponse;
import com.evms.Ev.managment.System.admin.entity.Admin;
import com.evms.Ev.managment.System.admin.mapper.AdminMapper;
import com.evms.Ev.managment.System.admin.repository.AdminRepository;

@Service
public class AdminProfileService {

    private final AdminRepository repository;
    private final PasswordChangeService passwords;

    public AdminProfileService(AdminRepository repository, PasswordChangeService passwords) {
        this.repository = repository;
        this.passwords = passwords;
    }

    @Transactional(readOnly = true)
    public AdminResponse getProfile(long id) {
        var account = repository.findByAdminIdAndStatus(id, AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return AdminMapper.toResponse(account);
    }

    @Transactional
    public void changePassword(long id, ChangePasswordRequest request) {
        var account = lockAccount(id);
        account.setPasswordHash(passwords.encodeNewPassword(request, account.getPasswordHash()));
    }

    private Admin lockAccount(long id) {
        return repository.findLockedByAdminIdAndStatus(id, AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
