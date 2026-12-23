package com.evms.Ev.managment.System.installation.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.controller.CompanyInstallationController;
import com.evms.Ev.managment.System.installation.controller.CompletionReportController;
import com.evms.Ev.managment.System.installation.controller.CustomerInstallationController;
import com.evms.Ev.managment.System.installation.controller.InstallationSchedulingController;
import com.evms.Ev.managment.System.invoice.InvoiceController;
import com.evms.Ev.managment.System.payment.PaymentController;

@RestControllerAdvice(assignableTypes = {CustomerInstallationController.class,
        InvoiceController.class, PaymentController.class,
        CompanyInstallationController.class, InstallationSchedulingController.class, CompletionReportController.class})
class InstallationExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidFields(MethodArgumentNotValidException exception) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the request fields.");
        problem.setProperty("invalidFields", exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .toList());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail invalidBody() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid request body.");
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail invalidParameters() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the request parameters and headers.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail rejectedRequest(ResponseStatusException exception) {
        return exception.getBody();
    }
}
