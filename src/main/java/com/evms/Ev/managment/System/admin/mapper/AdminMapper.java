package com.evms.Ev.managment.System.admin.mapper;

import com.evms.Ev.managment.System.admin.dto.AdminResponse;
import com.evms.Ev.managment.System.admin.entity.Admin;

public final class AdminMapper {

    private AdminMapper() {
    }

    public static AdminResponse toResponse(Admin admin) {
        return new AdminResponse(
                admin.getAdminId(),
                admin.getFullName(),
                admin.getEmail(),
                admin.getPhoneNumber(),
                admin.getStatus(),
                admin.getLastLoginAt(),
                admin.getCreatedAt(),
                admin.getUpdatedAt());
    }
}
