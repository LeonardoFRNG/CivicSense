package com.civicsense.backend.risk.api.dto;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.port.ExplanationOrigin;
import com.civicsense.backend.risk.service.RiskExplanationResult;

import java.util.List;

/**
 * DTO de respuesta que combina el resultado determinista del cálculo de riesgo con
 * la explicación en lenguaje simple para el ciudadano.
 */
public record RiskExplanationResponse(
        String idInmueble,
        double puntaje,
        RiskLevel nivel,
        String versionPesos,
        HazardType tipoAmenaza,
        List<FactorContributionResponse> factores,
        String explicacion,
        ExplanationOrigin origenExplicacion,
        String idZona,
        boolean construccionNueva
) {
    public static RiskExplanationResponse fromResult(RiskExplanationResult result, boolean incluirDetalleHogar) {
        RiskResult r = result.riesgo();
        List<FactorContributionResponse> factoresDto = r.factores().stream()
                .map(f -> FactorContributionResponse.fromDomain(f, incluirDetalleHogar))
                .toList();
        return new RiskExplanationResponse(
                r.idInmueble(),
                r.puntaje(),
                r.nivel(),
                r.versionPesos(),
                r.tipoAmenaza(),
                factoresDto,
                result.explicacion().texto(),
                result.explicacion().origen(),
                r.idZona(),
                r.construccionNueva()
        );
    }
}
