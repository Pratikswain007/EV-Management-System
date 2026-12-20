package com.evms.Ev.managment.System.installation.dto;

import com.evms.Ev.managment.System.installation.entity.InstallationTechnician;

public record TechnicianResponse(long technicianId, String employeeCode, String displayName, boolean active) {

    public static TechnicianResponse from(InstallationTechnician technician) {
        return new TechnicianResponse(technician.getTechnicianId(), technician.getEmployeeCode(),
                technician.getDisplayName(), technician.isActive());
    }
}
