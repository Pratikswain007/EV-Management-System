package com.evms.Ev.managment.System.warranty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.librepdf.openpdf.fonts.Liberation;
import org.openpdf.text.Document;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.evms.Ev.managment.System.warranty.Warranties.*;

@RestController
@RequiredArgsConstructor
public class WarrantyController {
    private static final String CUSTOMER="/api/customers/warranties";
    private static final String COMPANY="/api/companies/warranties";
    private static final String ADMIN="/api/admins/warranties";
    private final Warranties service;

    @PostMapping(COMPANY+"/plans")
    public Plan create(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Terms terms) {
        return service.create(jwt,terms);
    }

    @PostMapping(COMPANY+"/plans/{id}/retire")
    public void retire(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        service.retire(jwt,id);
    }

    @GetMapping({COMPANY+"/plans",ADMIN+"/plans"})
    public List<Plan> plans(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.plans(jwt,page,size);
    }

    @PostMapping({COMPANY,ADMIN})
    public Warranty register(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Issue issue) {
        return service.issue(jwt,issue);
    }

    @GetMapping({CUSTOMER,COMPANY,ADMIN})
    public List<Warranty> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return service.list(jwt,page,size);
    }

    @GetMapping({CUSTOMER+"/{id}",COMPANY+"/{id}",ADMIN+"/{id}"})
    public Warranty get(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        return service.get(jwt,id);
    }

    @PatchMapping(ADMIN+"/{id}")
    public Warranty edit(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Edit edit) {
        return service.edit(jwt,id,edit);
    }

    @GetMapping(ADMIN+"/{id}/history")
    public List<Entry> history(@PathVariable long id) {
        return service.history(id);
    }

    @GetMapping({CUSTOMER+"/{id}/certificate",COMPANY+"/{id}/certificate",ADMIN+"/{id}/certificate"})
    public ResponseEntity<byte[]> certificate(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) throws IOException {
        var w=service.get(jwt,id);
        var out=new ByteArrayOutputStream();
        var heading=Liberation.SANS_BOLD.create(16);
        var body=Liberation.SANS.create(11);
        try (var doc=new Document()) {
            PdfWriter.getInstance(doc,out);
            doc.open();
            doc.add(new Paragraph("Charger warranty certificate   W-"+id,heading));
            for (String line : List.of("Provider   "+w.provider(),"Plan   "+w.planName(),
                    "Asset   "+w.assetId()+"     Serial   "+w.serialNumber(),
                    "Coverage dates   "+w.startsOn()+" through "+w.expiresOn()+" UTC",
                    "Status at download   "+w.coverageStatus(),"Covered components",w.coverage(),
                    "Exclusions",w.exclusions())) {
                var paragraph=new Paragraph(line,body);
                paragraph.setSpacingBefore(12);
                doc.add(paragraph);
            }
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header("Content-Disposition","attachment; filename=warranty-"+id+".pdf").body(out.toByteArray());
    }
}
