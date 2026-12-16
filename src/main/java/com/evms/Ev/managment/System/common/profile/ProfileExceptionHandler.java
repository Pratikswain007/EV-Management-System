package com.evms.Ev.managment.System.common.profile;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.admin.controller.AdminProfileController;
import com.evms.Ev.managment.System.company.controller.EvCompanyProfileController;
import com.evms.Ev.managment.System.customer.controller.CustomerProfileController;

@RestControllerAdvice(assignableTypes = {CustomerProfileController.class, EvCompanyProfileController.class,
        AdminProfileController.class})
class ProfileExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidFields(MethodArgumentNotValidException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the submitted fields.");
        problem.setProperty("invalidFields", exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .toList());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail invalidBody() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON request.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail rejectedChange(ResponseStatusException exception) {
        return exception.getBody();
    }
}
