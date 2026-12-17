package com.modoc.domain.exception;

import org.springframework.http.HttpStatus;

/**
 * Error con código HTTP y mensaje para el cliente; GlobalExceptionHandler lo convierte en ErrorResponse.
 * El mensaje se muestra tal cual: no debe contener detalles internos.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
