package com.banking.exception;

public class ClosedAccountFreezeException extends RuntimeException {
    public ClosedAccountFreezeException() {
        super("Cannot freeze a closed account.");
    }
}
