package com.evms.Ev.managment.System.customer.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import jakarta.persistence.EntityManager;

import com.evms.Ev.managment.System.RepositoryMySqlTest;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.customer.entity.Customer;

@RepositoryMySqlTest
class CustomerRepositoryTest {

    @Autowired
    private CustomerRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAndLooksUpCustomer() {
        Customer saved = repository.saveAndFlush(customer("customer@example.test", AccountStatus.ACTIVE));
        Long id = saved.getCustomerId();
        entityManager.clear();

        assertThat(repository.findById(id)).isPresent();
        assertThat(repository.findByEmail("customer@example.test")).map(Customer::getCustomerId).contains(id);
        assertThat(repository.findByEmail("missing@example.test")).isEmpty();
        assertThat(repository.existsByEmail("customer@example.test")).isTrue();
        assertThat(repository.existsByEmail("missing@example.test")).isFalse();
        assertThat(repository.existsByPhoneNumber("5550100")).isTrue();
        assertThat(repository.existsByPhoneNumber("5550199")).isFalse();
        assertThat(repository.findByCustomerIdAndStatus(id, AccountStatus.ACTIVE)).isPresent();
        assertThat(repository.findByCustomerIdAndStatus(id, AccountStatus.SUSPENDED)).isEmpty();
    }

    @Test
    void filtersCountsAndPagesCustomers() {
        Customer first = repository.save(customer("first@example.test", AccountStatus.ACTIVE));
        Customer second = repository.save(customer("second@example.test", AccountStatus.ACTIVE));
        repository.save(customer("inactive@example.test", AccountStatus.INACTIVE));
        Sort sort = Sort.by("createdAt", "customerId").descending();

        var firstPage = repository.findByStatus(AccountStatus.ACTIVE, PageRequest.of(0, 1, sort));
        assertThat(firstPage.getContent()).extracting(Customer::getCustomerId).containsExactly(second.getCustomerId());
        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(repository.findByStatus(AccountStatus.ACTIVE, PageRequest.of(1, 1, sort)).getContent())
                .extracting(Customer::getCustomerId).containsExactly(first.getCustomerId());
        assertThat(repository.countByStatus(AccountStatus.ACTIVE)).isEqualTo(2);
        assertThat(repository.findByCityAndState("Bhubaneswar", "Odisha", PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(3);
        assertThat(repository.findByCityAndState("Bhubaneswar", "Kerala", PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void rejectsDuplicateEmail() {
        repository.saveAndFlush(customer("duplicate@example.test", AccountStatus.ACTIVE));
        assertThatThrownBy(() -> repository.saveAndFlush(customer("duplicate@example.test", AccountStatus.ACTIVE)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Customer customer(String email, AccountStatus status) {
        Customer customer = new Customer();
        customer.setFirstName("Test");
        customer.setEmail(email);
        customer.setPasswordHash("dummy-test-hash");
        customer.setPhoneNumber("5550100");
        customer.setStatus(status);
        customer.setCity("Bhubaneswar");
        customer.setState("Odisha");
        return customer;
    }
}
