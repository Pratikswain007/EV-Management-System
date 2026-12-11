package com.evms.Ev.managment.System.company.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.evms.Ev.managment.System.common.enums.VerificationStatus;

import com.evms.Ev.managment.System.RepositoryMySqlTest;
import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.company.entity.EvCompany;

@RepositoryMySqlTest
class EvCompanyRepositoryTest {

    @Autowired
    private EvCompanyRepository repository;

    @Test
    void savesAndLooksUpCompany() {
        EvCompany saved = company("company@example.test", AccountStatus.ACTIVE, VerificationStatus.PENDING);
        saved.setRegistrationNumber("REG-123");
        saved.setGstNumber("GST-123");
        repository.saveAndFlush(saved);

        assertThat(repository.findByEmail(saved.getEmail())).map(EvCompany::getCompanyId).contains(saved.getCompanyId());
        assertThat(repository.findByEmail("missing@example.test")).isEmpty();
        assertThat(repository.existsByEmail(saved.getEmail())).isTrue();
        assertThat(repository.existsByEmail("missing@example.test")).isFalse();
        assertThat(repository.existsByPhoneNumber("5550101")).isTrue();
        assertThat(repository.existsByRegistrationNumber("REG-123")).isTrue();
        assertThat(repository.existsByRegistrationNumber("REG-MISSING")).isFalse();
        assertThat(repository.existsByGstNumber("GST-123")).isTrue();
        assertThat(repository.existsByGstNumber("GST-MISSING")).isFalse();
        assertThat(repository.findByCompanyIdAndStatus(saved.getCompanyId(), AccountStatus.ACTIVE)).isPresent();
        assertThat(repository.findByCompanyIdAndStatus(saved.getCompanyId(), AccountStatus.SUSPENDED)).isEmpty();
    }

    @Test
    void filtersByStatusVerificationAndAddress() {
        EvCompany active = repository.save(company("active@example.test", AccountStatus.ACTIVE, VerificationStatus.VERIFIED));
        EvCompany inactive = repository.save(company("inactive@example.test", AccountStatus.INACTIVE, VerificationStatus.VERIFIED));
        repository.save(company("pending@example.test", AccountStatus.ACTIVE, VerificationStatus.PENDING));
        EvCompany otherCity = company("other@example.test", AccountStatus.ACTIVE, VerificationStatus.VERIFIED);
        otherCity.setCity("Cuttack");
        repository.save(otherCity);
        var pageable = PageRequest.of(0, 10, Sort.by("companyId"));

        var verified = repository.findByVerificationStatus(
                VerificationStatus.VERIFIED, PageRequest.of(0, 2, Sort.by("companyId")));
        assertThat(verified.getContent()).extracting(EvCompany::getCompanyId)
                .containsExactly(active.getCompanyId(), inactive.getCompanyId());
        assertThat(verified.getTotalElements()).isEqualTo(3);
        assertThat(verified.hasNext()).isTrue();
        assertThat(repository.countByVerificationStatus(VerificationStatus.VERIFIED)).isEqualTo(3);
        assertThat(repository.findByStatus(AccountStatus.ACTIVE, pageable).getTotalElements()).isEqualTo(3);
        assertThat(repository.findByStatusAndVerificationStatus(
                AccountStatus.ACTIVE, VerificationStatus.VERIFIED, pageable).getContent())
                .extracting(EvCompany::getCompanyId).containsExactly(active.getCompanyId(), otherCity.getCompanyId());
        assertThat(repository.findByCityAndStateAndStatusAndVerificationStatus(
                "Bhubaneswar", "Odisha", AccountStatus.ACTIVE, VerificationStatus.VERIFIED, pageable).getContent())
                .extracting(EvCompany::getCompanyId).containsExactly(active.getCompanyId());
    }

    @ParameterizedTest
    @EnumSource(UniqueField.class)
    void rejectsDuplicateCompanyIdentifier(UniqueField field) {
        EvCompany first = company("original@example.test", AccountStatus.ACTIVE, VerificationStatus.PENDING);
        first.setRegistrationNumber("REG-123");
        first.setGstNumber("GST-123");
        repository.saveAndFlush(first);

        EvCompany duplicate = company("different@example.test", AccountStatus.ACTIVE, VerificationStatus.PENDING);
        switch (field) {
            case EMAIL -> duplicate.setEmail(first.getEmail());
            case REGISTRATION_NUMBER -> duplicate.setRegistrationNumber(first.getRegistrationNumber());
            case GST_NUMBER -> duplicate.setGstNumber(first.getGstNumber());
        }

        assertThatThrownBy(() -> repository.saveAndFlush(duplicate)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private EvCompany company(String email, AccountStatus status, VerificationStatus verificationStatus) {
        EvCompany company = new EvCompany();
        company.setCompanyName("Test Company");
        company.setEmail(email);
        company.setPasswordHash("dummy-test-hash");
        company.setPhoneNumber("5550101");
        company.setStatus(status);
        company.setVerificationStatus(verificationStatus);
        company.setCity("Bhubaneswar");
        company.setState("Odisha");
        return company;
    }

    private enum UniqueField {
        EMAIL, REGISTRATION_NUMBER, GST_NUMBER
    }
}
