package com.aurenor.cash.common;

/** A request refused by a cash-management rule. The code is stable and safe to return to callers. */
public class CashException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code { NOT_FOUND, INVALID_REQUEST, DUPLICATE, CONFLICT }

    private final Code code;

    public CashException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
