package com.vetmanager.users;

import org.springframework.http.HttpStatus;

final class RbacError extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    RbacError(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    HttpStatus status() {
        return status;
    }

    String code() {
        return code;
    }
}
