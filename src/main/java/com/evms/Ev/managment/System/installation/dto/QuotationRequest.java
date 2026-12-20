package com.evms.Ev.managment.System.installation.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record QuotationRequest(
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal equipmentCost,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal labourCost,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal taxAmount) {
}
