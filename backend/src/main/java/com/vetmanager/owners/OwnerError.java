package com.vetmanager.owners;

import org.springframework.http.HttpStatus;

final class OwnerError extends RuntimeException {
    final HttpStatus status;
    final String code;
    final String field;

    OwnerError(HttpStatus status, String code, String detail, String field) {
        super(detail);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    static OwnerError invalid(String field, String message) {
        return new OwnerError(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDACION_FALLIDA", message, field);
    }

    static OwnerError conflict(String code, String message) {
        return new OwnerError(HttpStatus.CONFLICT, code, message, null);
    }
}
