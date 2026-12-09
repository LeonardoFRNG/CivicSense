package com.civicsense.backend.risk.service;

import com.civicsense.backend.risk.domain.RiskResult;

/**
 * Elemento de la lista priorizada que asocia una posición de prioridad (1 = mayor riesgo)
 * con el resultado del cálculo de riesgo del inmueble.
 */
public record PrioritizedRiskItem(
        int posicion,
        RiskResult riesgo
) {
}
