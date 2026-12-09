package com.civicsense.backend.risk.domain;

/** Parámetros de un escenario aplicados a los aportes antes del redondeo. */
public record RiskScenario(double factorAmenaza, double factorExposicion, Double materialMaximo,
                           Double estadoMaximo) {
    public static final RiskScenario BASE = new RiskScenario(1.0, 1.0, null, null);
}
