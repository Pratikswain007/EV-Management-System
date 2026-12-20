package com.evms.Ev.managment.System.installation.dto;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.evms.Ev.managment.System.installation.entity.InstallationRequest;

public record ScheduleResponse(OffsetDateTime startsAt, OffsetDateTime endsAt,
        Long technicianId, String technicianName) {

    public static ScheduleResponse from(InstallationRequest request) {
        if (request.getStartsAtUtc() == null) {
            return null;
        }
        var technician = request.getTechnician();
        return new ScheduleResponse(request.getStartsAtUtc().atOffset(ZoneOffset.UTC),
                request.getEndsAtUtc().atOffset(ZoneOffset.UTC),
                technician == null ? null : technician.getTechnicianId(),
                technician == null ? null : technician.getDisplayName());
    }
}
