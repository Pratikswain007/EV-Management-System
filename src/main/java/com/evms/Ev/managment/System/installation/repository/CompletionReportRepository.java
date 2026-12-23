package com.evms.Ev.managment.System.installation.repository;

import java.util.Optional;

import org.springframework.data.repository.Repository;

import com.evms.Ev.managment.System.installation.entity.CompletionReport;

public interface CompletionReportRepository extends Repository<CompletionReport, Long> {
    CompletionReport save(CompletionReport report);

    Optional<CompletionReport> findFirstByRequestIdOrderByReportVersionDesc(long requestId);

    Optional<CompletionReport> findByRequestIdAndReportVersion(long requestId, int reportVersion);
}
