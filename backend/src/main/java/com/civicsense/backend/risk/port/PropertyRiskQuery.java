package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.PropertyRiskInput;

/**
 * Criterios de filtro soportados por el proveedor de datos de entrada de inmuebles.
 */
public record PropertyRiskQuery(
        String zona,
        String barrio,
        HazardType amenaza
) {
    public boolean coincide(PropertyRiskInput inmueble) {
        return (coincideTexto(inmueble.idZona(), zona) || coincideTexto(inmueble.zona(), zona))
                && coincideTexto(inmueble.barrio(), barrio)
                && (amenaza == null || inmueble.tipoAmenaza() == amenaza);
    }

    private static boolean coincideTexto(String actual, String filtro) {
        return filtro == null || filtro.isBlank() || (actual != null && actual.strip().equalsIgnoreCase(filtro.strip()));
    }
}
