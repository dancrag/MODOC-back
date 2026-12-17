package com.modoc.domain.exception;

/** La operación no es válida para el estado actual de la orden. */
public class OperacionNoPermitidaException extends IllegalStateException implements ErrorNegocio {

    public OperacionNoPermitidaException(String message) {
        super(message);
    }
}
