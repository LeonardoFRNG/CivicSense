package com.civicsense.backend.risk.domain;

import java.util.List;

/**
 * Resultado completo, determinista y explicable del cálculo de riesgo para un inmueble.
 */
public record RiskResult(
        String idInmueble,
        String zona,
        String barrio,
        double puntaje,
        RiskLevel nivel,
        String versionPesos,
        HazardType tipoAmenaza,
        List<FactorContribution> factores,
        String idZona,
        boolean construccionNueva
) {
}
