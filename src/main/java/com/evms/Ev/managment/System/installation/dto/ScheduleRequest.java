package com.evms.Ev.managment.System.installation.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotNull;

public record ScheduleRequest(@NotNull OffsetDateTime startsAt, @NotNull OffsetDateTime endsAt) {
}
