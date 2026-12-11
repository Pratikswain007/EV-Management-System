package com.evms.Ev.managment.System;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@EnabledIfEnvironmentVariable(named = "EVMS_REPOSITORY_TEST_PORT", matches = "[0-9]+")
@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:${EVMS_REPOSITORY_TEST_PORT}/ev_management_repository_test",
        "spring.datasource.username=${EVMS_REPOSITORY_TEST_USERNAME}",
        "spring.datasource.password=${EVMS_REPOSITORY_TEST_PASSWORD}",
        "spring.flyway.url=${spring.datasource.url}",
        "spring.flyway.user=${spring.datasource.username}",
        "spring.flyway.password=${spring.datasource.password}"
})
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
public @interface RepositoryMySqlTest {
}
