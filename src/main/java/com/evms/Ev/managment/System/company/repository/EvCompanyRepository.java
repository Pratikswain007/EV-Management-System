package com.evms.Ev.managment.System.company.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.evms.Ev.managment.System.company.entity.EvCompany;

public interface EvCompanyRepository extends JpaRepository<EvCompany, Long> {

    Optional<EvCompany> findByEmail(String email);

    boolean existsByEmail(String email);
}
