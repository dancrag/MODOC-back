package com.modoc.domain.exception;

/** La orden solicitada no existe. Extiende IllegalArgumentException por compatibilidad. */
public class OrdenNoEncontradaException extends IllegalArgumentException implements ErrorNegocio {

    public static final String MENSAJE = "Orden no encontrada";

    public OrdenNoEncontradaException() {
        super(MENSAJE);
    }
}
