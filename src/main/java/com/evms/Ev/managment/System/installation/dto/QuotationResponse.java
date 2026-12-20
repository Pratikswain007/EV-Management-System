package com.evms.Ev.managment.System.installation.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.evms.Ev.managment.System.installation.entity.InstallationQuotation;
import com.evms.Ev.managment.System.installation.enums.QuotationStatus;

public record QuotationResponse(String currency, BigDecimal equipmentCost, BigDecimal labourCost,
        BigDecimal taxAmount, BigDecimal total, QuotationStatus status, LocalDateTime quotedAt,
        LocalDateTime decidedAt, String rejectionReason) {

    public static QuotationResponse from(InstallationQuotation quote) {
        return new QuotationResponse("INR", quote.getEquipmentCost(), quote.getLabourCost(),
                quote.getTaxAmount(), quote.total(), quote.getStatus(), quote.getQuotedAt(),
                quote.getDecidedAt(), quote.getRejectionReason());
    }
}
