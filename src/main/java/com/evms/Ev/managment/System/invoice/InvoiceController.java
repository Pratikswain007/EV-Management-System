package com.evms.Ev.managment.System.invoice;

import java.io.IOException;
import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class InvoiceController {
    private static final String COMPANY = "/api/companies/invoices";
    private static final String CUSTOMER = "/api/customers/invoices";
    private final InvoiceService invoices;

    public record IssueRequest(@NotNull LocalDate dueDate) {
    }

    @PostMapping("/api/companies/installation-requests/{requestId}/invoice")
    public InvoiceResponse draft(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long requestId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._~-]{1,128}") String key) {
        return invoices.draft(account(jwt), requestId, key);
    }

    @PatchMapping(COMPANY + "/{id}/issue")
    public InvoiceResponse issue(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
            @Valid @RequestBody IssueRequest input) {
        return invoices.issue(account(jwt), id, input.dueDate());
    }

    @PatchMapping(COMPANY + "/{id}/cancel")
    public InvoiceResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return invoices.cancel(account(jwt), id);
    }

    @GetMapping(COMPANY)
    public PagedModel<InvoiceResponse> companyHistory(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(invoices.companyHistory(account(jwt), pagination(page, size)));
    }

    @GetMapping(COMPANY + "/{id}")
    public InvoiceResponse companyInvoice(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return invoices.companyInvoice(account(jwt), id);
    }

    @GetMapping(COMPANY + "/{id}/pdf")
    public ResponseEntity<byte[]> companyPdf(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id)
            throws IOException {
        return download(invoices.companyInvoice(account(jwt), id));
    }

    @GetMapping(CUSTOMER)
    public PagedModel<InvoiceResponse> customerHistory(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return new PagedModel<>(invoices.customerHistory(account(jwt), pagination(page, size)));
    }

    @GetMapping(CUSTOMER + "/{id}")
    public InvoiceResponse customerInvoice(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return invoices.customerInvoice(account(jwt), id);
    }

    @GetMapping(CUSTOMER + "/{id}/pdf")
    public ResponseEntity<byte[]> customerPdf(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id)
            throws IOException {
        return download(invoices.customerInvoice(account(jwt), id));
    }

    private static ResponseEntity<byte[]> download(InvoiceResponse invoice) throws IOException {
        if (invoice.issueDate() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Issue the invoice before downloading it.");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + invoice.invoiceNumber() + ".pdf\"")
                .body(InvoicePdf.render(invoice));
    }

    private static PageRequest pagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid invoice page or size.");
        }
        return PageRequest.of(page, size, Sort.by("invoiceId").descending());
    }

    private static long account(Jwt jwt) {
        return jwt.<Number>getClaim("accountId").longValue();
    }
}
