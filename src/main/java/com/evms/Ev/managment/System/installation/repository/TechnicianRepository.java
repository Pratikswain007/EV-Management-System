package com.evms.Ev.managment.System.installation.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.evms.Ev.managment.System.installation.entity.InstallationTechnician;

public interface TechnicianRepository extends JpaRepository<InstallationTechnician, Long> {

    Page<InstallationTechnician> findByCompanyId(long companyId, Pageable pageable);

    Optional<InstallationTechnician> findByCompanyIdAndTechnicianId(long companyId, long technicianId);

    boolean existsByCompanyIdAndEmployeeCode(long companyId, String employeeCode);
}
