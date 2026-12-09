package com.civicsense.backend.risk.service;

import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.port.ExplanationResult;

/**
 * Resultado combinado que une el cálculo determinista de riesgo con su explicación ciudadana.
 */
public record RiskExplanationResult(
        RiskResult riesgo,
        ExplanationResult explicacion
) {
}
