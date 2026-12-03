package com.banking.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class AccountFrozenException extends IllegalStateException {
    public AccountFrozenException() {
        super("Account is frozen. Contact administrator.");
    }
}
