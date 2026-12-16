package com.evms.Ev.managment.System.common.registration;

import static org.springframework.security.config.Customizer.withDefaults;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import com.evms.Ev.managment.System.company.controller.EvCompanyRegistrationController;
import com.evms.Ev.managment.System.customer.controller.CustomerRegistrationController;

import jakarta.servlet.DispatcherType;

@Configuration(proxyBeanMethods = false)
public class RegistrationSecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        var customerRegistration = paths.matcher(HttpMethod.POST, CustomerRegistrationController.REGISTRATION_PATH);
        var companyRegistration = paths.matcher(HttpMethod.POST, EvCompanyRegistrationController.REGISTRATION_PATH);

        return http
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(customerRegistration, companyRegistration).permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.ignoringRequestMatchers(customerRegistration, companyRegistration))
                .httpBasic(withDefaults())
                .formLogin(withDefaults())
                .build();
    }
}
