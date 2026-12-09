package com.civicsense.backend.risk.domain;

/**
 * Resultado del cálculo individual de un factor de riesgo y su aporte al puntaje total.
 */
public record FactorContribution(
        String codigo,
        String nombre,
        FactorGroup grupo,
        String valorOriginal,
        double valorNormalizado,
        double peso,
        double contribucion,
        boolean datoFaltante
) {
}
