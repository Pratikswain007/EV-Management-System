package com.evms.Ev.managment.System.common.registration;

import java.sql.SQLException;

import org.springframework.dao.DataIntegrityViolationException;

public class DuplicateAccountException extends RuntimeException {

    public DuplicateAccountException(String message) {
        super(message);
    }

    public static RuntimeException translateOnInsert(DataIntegrityViolationException failure) {
        // MySQL error 1062 identifies a duplicate unique key, including inserts that race.
        if (failure.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == 1062) {
            return new DuplicateAccountException("An account with the same unique details already exists.");
        }
        return failure;
    }
}
