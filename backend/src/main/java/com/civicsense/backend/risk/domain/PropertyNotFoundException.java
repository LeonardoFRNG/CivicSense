package com.civicsense.backend.risk.domain;

/**
 * Excepción lanzada cuando no existe un inmueble con el identificador consultado.
 */
public class PropertyNotFoundException extends RuntimeException {

    private final String idInmueble;

    public PropertyNotFoundException(String idInmueble) {
        super("No se encontró el inmueble con identificador '" + idInmueble + "'.");
        this.idInmueble = idInmueble;
    }

    public String getIdInmueble() {
        return idInmueble;
    }
}
