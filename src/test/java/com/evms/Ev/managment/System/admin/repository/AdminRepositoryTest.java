package com.evms.Ev.managment.System.admin.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import com.evms.Ev.managment.System.RepositoryMySqlTest;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.admin.entity.Admin;

@RepositoryMySqlTest
class AdminRepositoryTest {

    @Autowired
    private AdminRepository repository;

    @Test
    void looksUpAndFiltersAdmins() {
        Admin active = repository.saveAndFlush(admin("active-admin@example.test", AccountStatus.ACTIVE));
        repository.saveAndFlush(admin("suspended-admin@example.test", AccountStatus.SUSPENDED));

        assertThat(repository.findByEmail(active.getEmail())).map(Admin::getAdminId).contains(active.getAdminId());
        assertThat(repository.findByEmail("missing@example.test")).isEmpty();
        assertThat(repository.existsByEmail(active.getEmail())).isTrue();
        assertThat(repository.existsByEmail("missing@example.test")).isFalse();
        assertThat(repository.findByAdminIdAndStatus(active.getAdminId(), AccountStatus.ACTIVE)).isPresent();
        assertThat(repository.findByAdminIdAndStatus(active.getAdminId(), AccountStatus.SUSPENDED)).isEmpty();
        assertThat(repository.findByStatus(AccountStatus.ACTIVE, PageRequest.of(0, 10)).getContent())
                .extracting(Admin::getAdminId).containsExactly(active.getAdminId());
        assertThat(repository.countByStatus(AccountStatus.ACTIVE)).isEqualTo(1);
    }

    @Test
    void rejectsDuplicateEmail() {
        repository.saveAndFlush(admin("duplicate@example.test", AccountStatus.ACTIVE));
        assertThatThrownBy(() -> repository.saveAndFlush(admin("duplicate@example.test", AccountStatus.ACTIVE)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Admin admin(String email, AccountStatus status) {
        Admin admin = new Admin();
        admin.setFullName("Test Admin");
        admin.setEmail(email);
        admin.setPasswordHash("dummy-test-hash");
        admin.setStatus(status);
        return admin;
    }
}
