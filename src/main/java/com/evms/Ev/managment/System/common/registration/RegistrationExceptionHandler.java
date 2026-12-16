package com.evms.Ev.managment.System.common.registration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.evms.Ev.managment.System.company.controller.EvCompanyRegistrationController;
import com.evms.Ev.managment.System.customer.controller.CustomerRegistrationController;

@RestControllerAdvice(assignableTypes = {CustomerRegistrationController.class, EvCompanyRegistrationController.class})
class RegistrationExceptionHandler {

    @ExceptionHandler(DuplicateAccountException.class)
    ProblemDetail duplicateAccount(DuplicateAccountException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidRegistration(MethodArgumentNotValidException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the registration fields.");
        problem.setProperty("invalidFields", exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .toList());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail invalidBody() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON registration request.");
    }
}
