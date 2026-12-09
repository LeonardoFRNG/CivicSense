package com.civicsense.backend.risk.domain;

/**
 * Datos de entrada de un inmueble requeridos para calcular su riesgo territorial explicable.
 *
 * <p>No incluye datos personales ni identificación de hogares; los campos demográficos son
 * conteos agregados por inmueble. Cualquier atributo opcional o nulo activa el tratamiento de
 * dato faltante (valor normalizado 0.5) en su factor correspondiente.</p>
 */
public record PropertyRiskInput(
        String idInmueble,
        String zona,
        String barrio,
        HazardType tipoAmenaza,
        String nivelAmenaza,
        Double distanciaCauceMetros,
        Double pendienteGrados,
        String material,
        String estadoEstructural,
        Boolean ocupacionInformal,
        Integer menoresDeCinco,
        Integer adultosMayores,
        Integer personasConDiscapacidad,
        Integer totalPersonas,
        String grupoSisben,
        Integer personasExpuestas,
        Integer eventosPrevios,
        String idZona,
        boolean construccionNueva
) {
    public PropertyRiskInput(String idInmueble, String zona, String barrio, HazardType tipoAmenaza,
                             String nivelAmenaza, Double distanciaCauceMetros, Double pendienteGrados,
                             String material, String estadoEstructural, Boolean ocupacionInformal,
                             Integer menoresDeCinco, Integer adultosMayores, Integer personasConDiscapacidad,
                             Integer totalPersonas, String grupoSisben, Integer personasExpuestas, Integer eventosPrevios) {
        this(idInmueble, zona, barrio, tipoAmenaza, nivelAmenaza, distanciaCauceMetros, pendienteGrados,
                material, estadoEstructural, ocupacionInformal, menoresDeCinco, adultosMayores,
                personasConDiscapacidad, totalPersonas, grupoSisben, personasExpuestas, eventosPrevios, zona, false);
    }
}
