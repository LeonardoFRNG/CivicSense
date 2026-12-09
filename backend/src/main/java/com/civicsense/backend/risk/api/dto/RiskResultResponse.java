package com.civicsense.backend.risk.api.dto;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;

import java.util.List;

/**
 * DTO de respuesta para el riesgo explicable de un inmueble individual.
 */
public record RiskResultResponse(
        String idInmueble,
        double puntaje,
        RiskLevel nivel,
        String versionPesos,
        HazardType tipoAmenaza,
        List<FactorContributionResponse> factores,
        String idZona,
        boolean construccionNueva
) {
    public static RiskResultResponse fromDomain(RiskResult domain, boolean incluirDetalleHogar) {
        List<FactorContributionResponse> factoresDto = domain.factores().stream()
                .map(f -> FactorContributionResponse.fromDomain(f, incluirDetalleHogar))
                .toList();
        return new RiskResultResponse(
                domain.idInmueble(),
                domain.puntaje(),
                domain.nivel(),
                domain.versionPesos(),
                domain.tipoAmenaza(),
                factoresDto,
                domain.idZona(),
                domain.construccionNueva()
        );
    }
}
