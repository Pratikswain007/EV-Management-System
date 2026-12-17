package com.evms.Ev.managment.System.company.dto;

import com.evms.Ev.managment.System.company.entity.EvCompany;

public record InstallerSummary(Long companyId, String companyName, String city, String state,
        String website, String description) {

    public static InstallerSummary from(EvCompany company) {
        return new InstallerSummary(company.getCompanyId(), company.getCompanyName(), company.getCity(),
                company.getState(), company.getWebsite(), company.getDescription());
    }
}
