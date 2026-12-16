package com.evms.Ev.managment.System.auth;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.evms.Ev.managment.System.admin.controller.AdminLoginController;
import com.evms.Ev.managment.System.company.controller.EvCompanyLoginController;
import com.evms.Ev.managment.System.customer.controller.CustomerLoginController;

@RestControllerAdvice(assignableTypes = {CustomerLoginController.class, EvCompanyLoginController.class,
        AdminLoginController.class})
class AuthenticationExceptionHandler {

    @ExceptionHandler(BadCredentialsException.class)
    ProblemDetail invalidCredentials() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ProblemDetail invalidRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Provide a valid email and password.");
    }
}
