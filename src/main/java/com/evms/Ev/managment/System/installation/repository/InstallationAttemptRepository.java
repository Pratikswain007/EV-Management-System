package com.evms.Ev.managment.System.installation.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import com.evms.Ev.managment.System.installation.entity.InstallationAttempt;

public interface InstallationAttemptRepository extends Repository<InstallationAttempt, Long> {
    InstallationAttempt save(InstallationAttempt attempt);

    Optional<InstallationAttempt> findByRequestIdAndAttemptNumber(long requestId, int attemptNumber);

    Page<InstallationAttempt> findByRequestIdOrderByAttemptNumberDesc(long requestId, Pageable pageable);
}
