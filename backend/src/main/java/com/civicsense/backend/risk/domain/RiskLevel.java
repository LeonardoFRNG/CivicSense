package com.civicsense.backend.risk.domain;

import com.civicsense.backend.risk.config.RiskWeightsProperties;

/**
 * Niveles de riesgo clasificados según los cortes configurados en {@code civicsense.risk.thresholds}.
 */
public enum RiskLevel {
    CRITICO,
    ALTO,
    MEDIO,
    BAJO;

    /**
     * Clasifica un puntaje (0 a 100) en su nivel de riesgo según los umbrales configurados.
     */
    public static RiskLevel fromScore(double puntaje, RiskWeightsProperties.Thresholds thresholds) {
        if (puntaje >= thresholds.critico()) {
            return CRITICO;
        }
        if (puntaje >= thresholds.alto()) {
            return ALTO;
        }
        if (puntaje >= thresholds.medio()) {
            return MEDIO;
        }
        return BAJO;
    }
}
