package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.PropertyRiskInput;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de salida para obtener los datos territoriales y físicos de los inmuebles.
 */
public interface PropertyRiskInputProvider {

    /**
     * Busca un inmueble por su identificador único.
     */
    Optional<PropertyRiskInput> findById(String idInmueble);

    /**
     * Lista inmuebles filtrando opcionalmente por zona, barrio y tipo de amenaza.
     */
    List<PropertyRiskInput> findAll(PropertyRiskQuery query);
}
