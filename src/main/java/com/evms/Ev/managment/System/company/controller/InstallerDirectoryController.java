package com.evms.Ev.managment.System.company.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;
import com.evms.Ev.managment.System.company.dto.InstallerSummary;
import com.evms.Ev.managment.System.company.repository.EvCompanyRepository;

@RestController
public class InstallerDirectoryController {

    private static final Sort DIRECTORY_ORDER = Sort.by("companyName", "companyId");

    private final EvCompanyRepository companies;

    public InstallerDirectoryController(EvCompanyRepository companies) {
        this.companies = companies;
    }

    @GetMapping("/api/customers/installers")
    public PagedModel<InstallerSummary> list(
            @RequestParam String city, @RequestParam String state,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var cityFilter = location("City", city);
        var stateFilter = location("State", state);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use a nonnegative page, a size between 1 and 100, and an offset within the supported range.");
        }

        var pageable = PageRequest.of(page, size, DIRECTORY_ORDER);
        var matches = companies.findByCityAndStateAndStatusAndVerificationStatus(
                cityFilter, stateFilter, AccountStatus.ACTIVE, VerificationStatus.VERIFIED, pageable);
        return new PagedModel<>(matches.map(InstallerSummary::from));
    }

    private String location(String field, String value) {
        var trimmed = value.strip();
        if (trimmed.isEmpty() || trimmed.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    field + " must contain between 1 and 100 characters.");
        }
        return trimmed;
    }
}
