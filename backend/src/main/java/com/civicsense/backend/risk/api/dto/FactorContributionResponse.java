package com.civicsense.backend.risk.api.dto;

import com.civicsense.backend.risk.domain.FactorCode;
import com.civicsense.backend.risk.domain.FactorContribution;
import com.civicsense.backend.risk.domain.FactorGroup;

import java.util.Set;

/**
 * DTO de respuesta para la contribución individual de un factor al puntaje de riesgo.
 */
public record FactorContributionResponse(
        String codigo,
        String nombre,
        FactorGroup grupo,
        String valorOriginal,
        double valorNormalizado,
        double peso,
        double contribucion,
        boolean datoFaltante
) {
    /**
     * Factores cuyo valor original proviene de datos socioeconómicos o demográficos de hogares
     * y no debe exponerse en vistas públicas.
     */
    private static final Set<String> FACTORES_DATO_HOGAR = Set.of(
            FactorCode.POBLACION_VULNERABLE.codigo(),
            FactorCode.GRUPO_SISBEN.codigo(),
            FactorCode.PERSONAS_EXPUESTAS.codigo()
    );

    private static final String VALOR_RESERVADO = "Reservado (uso interno)";

    public static FactorContributionResponse fromDomain(FactorContribution domain, boolean incluirDetalleHogar) {
        String valorVisible = (!incluirDetalleHogar && !domain.datoFaltante() && FACTORES_DATO_HOGAR.contains(domain.codigo()))
                ? VALOR_RESERVADO
                : domain.valorOriginal();

        return new FactorContributionResponse(
                domain.codigo(),
                domain.nombre(),
                domain.grupo(),
                valorVisible,
                domain.valorNormalizado(),
                domain.peso(),
                domain.contribucion(),
                domain.datoFaltante()
        );
    }
}
