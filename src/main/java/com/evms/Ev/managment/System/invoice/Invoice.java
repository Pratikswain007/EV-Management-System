package com.evms.Ev.managment.System.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.hibernate.annotations.BatchSize;

import com.evms.Ev.managment.System.installation.entity.InstallationRequest;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "invoices")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Invoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceId;
    private Long requestId;
    private Long reportId;
    private Long warrantyRequestId;
    private Long claimId;
    private boolean collectionClosed;
    private Long companyId;
    private Long customerId;
    private String companyName;
    private String gstNumber;
    private String customerName;
    private String serviceAddress;
    @Column(columnDefinition = "CHAR(3)")
    private String currency;
    private String draftKey;
    private LocalDateTime createdAtUtc;
    private String invoiceNumber;
    private LocalDate issueDate;
    private LocalDate dueDate;
    private LocalDateTime cancelledAtUtc;

    @ElementCollection
    @CollectionTable(name = "invoice_items", joinColumns = @JoinColumn(name = "invoice_id"))
    @MapKeyColumn(name = "category")
    @Column(name = "amount", precision = 12, scale = 2)
    @BatchSize(size = 50)
    private Map<String, BigDecimal> items = new LinkedHashMap<>();

    Invoice(InstallationRequest request, long reportId, String key, LocalDateTime now) {
        this.requestId = request.getRequestId();
        this.reportId = reportId;
        draftKey = key;
        createdAtUtc = now;
        var company = request.getCompany();
        companyId = company.getCompanyId();
        companyName = company.getCompanyName();
        gstNumber = company.getGstNumber();
        var customer = request.getCustomer();
        customerId = customer.getCustomerId();
        customerName = customer.getFirstName() + (customer.getLastName() == null ? "" : " " + customer.getLastName());
        serviceAddress = String.join(", ", request.getInstallationAddress(), request.getCity(),
                request.getState(), request.getCountry(), request.getPostalCode());
        currency = "INR";
        var quote = request.getQuotation();
        items.put("EQUIPMENT", quote.getEquipmentCost());
        items.put("LABOUR", quote.getLabourCost());
        items.put("TAX", quote.getTaxAmount());
    }

    void issue(LocalDate today, LocalDate due) {
        invoiceNumber = "EV-" + today.getYear() + "-" + invoiceId;
        issueDate = today;
        dueDate = due;
    }

    void cancel(LocalDateTime now) {
        cancelledAtUtc = now;
    }

    String status(LocalDate today, BigDecimal balance) {
        if (collectionClosed) return "CLOSED";
        if (cancelledAtUtc != null) {
            return "CANCELLED";
        }
        if (issueDate == null) {
            return "DRAFT";
        }
        return balance.signum() > 0 && today.isAfter(dueDate) ? "OVERDUE" : "ISSUED";
    }
}
