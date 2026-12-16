package com.evms.Ev.managment.System.customer.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.customer.entity.Customer;

import jakarta.persistence.LockModeType;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Customer> findLockedByCustomerId(Long customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Customer> findLockedByCustomerIdAndStatus(Long accountId, AccountStatus status);

    Optional<Customer> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    Optional<Customer> findByCustomerIdAndStatus(Long customerId, AccountStatus status);

    Page<Customer> findByStatus(AccountStatus status, Pageable pageable);

    Page<Customer> findByCityAndState(String city, String state, Pageable pageable);

    long countByStatus(AccountStatus status);
}
