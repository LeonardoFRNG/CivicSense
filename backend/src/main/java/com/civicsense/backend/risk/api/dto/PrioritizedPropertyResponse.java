package com.civicsense.backend.risk.api.dto;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.service.PrioritizedRiskItem;

import java.util.List;

/**
 * DTO de respuesta para un inmueble dentro de la lista priorizada por riesgo.
 * Incluye la posición de prioridad (1 = mayor riesgo) sin exponer datos de hogares en vistas públicas.
 */
public record PrioritizedPropertyResponse(
        int posicion,
        String idInmueble,
        String zona,
        String barrio,
        double puntaje,
        RiskLevel nivel,
        String versionPesos,
        HazardType tipoAmenaza,
        List<FactorContributionResponse> factores,
        String idZona,
        boolean construccionNueva
) {
    public static PrioritizedPropertyResponse fromItem(PrioritizedRiskItem item, boolean incluirDetalleHogar) {
        RiskResult r = item.riesgo();
        List<FactorContributionResponse> factoresDto = r.factores().stream()
                .map(f -> FactorContributionResponse.fromDomain(f, incluirDetalleHogar))
                .toList();
        return new PrioritizedPropertyResponse(
                item.posicion(),
                r.idInmueble(),
                r.zona(),
                r.barrio(),
                r.puntaje(),
                r.nivel(),
                r.versionPesos(),
                r.tipoAmenaza(),
                factoresDto,
                r.idZona(),
                r.construccionNueva()
        );
    }
}
