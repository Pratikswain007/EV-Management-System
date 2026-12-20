package com.evms.Ev.managment.System.installation.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.evms.Ev.managment.System.installation.enums.QuotationStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InstallationQuotation {

    @Column(name = "equipment_cost", precision = 12, scale = 2)
    private BigDecimal equipmentCost;

    @Column(name = "labour_cost", precision = 12, scale = 2)
    private BigDecimal labourCost;

    @Column(name = "tax_amount", precision = 12, scale = 2)
    private BigDecimal taxAmount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "quotation_status", length = 30)
    private QuotationStatus status;

    @Column(name = "quoted_at")
    private LocalDateTime quotedAt;

    @Column(name = "quotation_decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "quotation_rejection_reason", length = 500)
    private String rejectionReason;

    public InstallationQuotation(BigDecimal equipmentCost, BigDecimal labourCost, BigDecimal taxAmount) {
        this.equipmentCost = equipmentCost.setScale(2);
        this.labourCost = labourCost.setScale(2);
        this.taxAmount = taxAmount.setScale(2);
        this.status = QuotationStatus.ISSUED;
        this.quotedAt = LocalDateTime.now();
    }

    public BigDecimal total() {
        return equipmentCost.add(labourCost).add(taxAmount);
    }

    public boolean hasSamePrices(InstallationQuotation other) {
        return equipmentCost.compareTo(other.equipmentCost) == 0
                && labourCost.compareTo(other.labourCost) == 0
                && taxAmount.compareTo(other.taxAmount) == 0;
    }

    public void approve() {
        status = QuotationStatus.APPROVED;
        decidedAt = LocalDateTime.now();
    }

    public void reject(String reason) {
        status = QuotationStatus.REJECTED;
        decidedAt = LocalDateTime.now();
        rejectionReason = reason;
    }
}
