package com.modoc.domain.exception;

/** Un dato de la petición no cumple una regla de negocio. */
public class DatoInvalidoException extends IllegalArgumentException implements ErrorNegocio {

    public DatoInvalidoException(String message) {
        super(message);
    }
}
