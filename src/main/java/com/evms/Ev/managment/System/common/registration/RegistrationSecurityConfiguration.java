package com.evms.Ev.managment.System.common.registration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import com.evms.Ev.managment.System.admin.controller.AdminLoginController;
import com.evms.Ev.managment.System.company.controller.EvCompanyLoginController;
import com.evms.Ev.managment.System.company.controller.EvCompanyRegistrationController;
import com.evms.Ev.managment.System.customer.controller.CustomerLoginController;
import com.evms.Ev.managment.System.customer.controller.CustomerRegistrationController;
import com.evms.Ev.managment.System.security.AccountTokenConverter;

import jakarta.servlet.DispatcherType;

@Configuration(proxyBeanMethods = false)
public class RegistrationSecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccountTokenConverter accounts) throws Exception {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // API authentication uses the Authorization header, with no session or cookie credentials.
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/webhooks/razorpay").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                CustomerRegistrationController.REGISTRATION_PATH,
                                EvCompanyRegistrationController.REGISTRATION_PATH,
                                CustomerLoginController.LOGIN_PATH,
                                EvCompanyLoginController.LOGIN_PATH,
                                AdminLoginController.LOGIN_PATH).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/technicians/login", "/api/technicians/activate").permitAll()
                        .requestMatchers("/api/technicians/**").hasRole("TECHNICIAN")
                        .requestMatchers("/api/customers/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/companies/warranties", "/api/companies/warranties/**",
                                "/api/companies/chargers", "/api/companies/chargers/**")
                        .hasAuthority("COMPANY_VERIFIED")
                        .requestMatchers("/api/companies/dashboard", "/api/companies/tickets/**", "/api/companies/tickets", "/api/companies/installation-requests/**", "/api/companies/technicians/**",
                                "/api/companies/invoices/**", "/api/companies/payments/**")
                        .hasAuthority("COMPANY_VERIFIED")
                        .requestMatchers("/api/companies/**").hasRole("EV_COMPANY")
                        .requestMatchers("/api/admins/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(accounts)))
                .build();
    }
}
