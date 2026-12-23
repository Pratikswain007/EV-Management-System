package com.evms.Ev.managment.System.installation.mapper;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.installation.dto.CreateInstallationRequest;
import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.QuotationResponse;
import com.evms.Ev.managment.System.installation.dto.ScheduleResponse;
import com.evms.Ev.managment.System.installation.entity.InstallationRequest;

public final class InstallationRequestMapper {

    private InstallationRequestMapper() {
    }

    public static InstallationRequest create(Customer customer, EvCompany company,
            CreateInstallationRequest input, String key) {
        return new InstallationRequest(customer, company, input.installationAddress(),
                input.city(), input.state(), input.country(), input.postalCode(), input.chargerType(),
                input.preferredInstallationDate(), input.additionalNotes(), key);
    }

    public static CreateInstallationRequest originalSubmission(InstallationRequest request) {
        return new CreateInstallationRequest(request.getCompany().getCompanyId(), request.getInstallationAddress(),
                request.getCity(), request.getState(), request.getCountry(), request.getPostalCode(),
                request.getChargerType(), request.getPreferredInstallationDate(), request.getAdditionalNotes());
    }

    public static InstallationRequestResponse toResponse(InstallationRequest request) {
        var company = request.getCompany();
        return new InstallationRequestResponse(request.getRequestId(), company.getCompanyId(), company.getCompanyName(),
                request.getInstallationAddress(), request.getCity(), request.getState(), request.getCountry(),
                request.getPostalCode(), request.getChargerType(), request.getPreferredInstallationDate(),
                request.getAdditionalNotes(), request.getStatus(), request.getAttemptNumber(), request.getAcceptedAt(),
                request.getRejectedAt(), request.getRejectionReason(), request.getCancellationReason(),
                request.getCancelledAt(),
                request.getQuotation() == null ? null : QuotationResponse.from(request.getQuotation()),
                ScheduleResponse.from(request), utc(request.getStartedAtUtc()), utc(request.getCompletedAtUtc()),
                request.getCreatedAt(), request.getUpdatedAt());
    }

    private static OffsetDateTime utc(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }
}
