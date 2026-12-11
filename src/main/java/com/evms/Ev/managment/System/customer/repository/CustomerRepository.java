package com.evms.Ev.managment.System.customer.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.customer.entity.Customer;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    Optional<Customer> findByCustomerIdAndStatus(Long customerId, AccountStatus status);

    Page<Customer> findByStatus(AccountStatus status, Pageable pageable);

    Page<Customer> findByCityAndState(String city, String state, Pageable pageable);

    long countByStatus(AccountStatus status);
}
