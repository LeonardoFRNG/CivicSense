package com.civicsense.backend.risk.config;

import com.civicsense.backend.domain.enums.InterventionMeasure;
import com.civicsense.backend.risk.domain.RiskFactorMappings;
import com.civicsense.backend.risk.domain.RiskScenario;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("civicsense.risk.plan")
public record ZonePlanProperties(
        @DecimalMin("0.0") @DecimalMax("1.0") double proporcionCriticosDeslizamiento,
        @DecimalMin("0.0") double distanciaReubicacionCauceMetros,
        @DecimalMin("0.0") @DecimalMax("1.0") double reduccionMitigar,
        @DecimalMin("0.0") @DecimalMax("1.0") double reduccionReubicar,
        @NotBlank String materialMejorado,
        @NotBlank String estadoMejorado
) {
    public ZonePlanProperties {
        if (RiskFactorMappings.lookup(RiskFactorMappings.MATERIAL_MAP, materialMejorado).isEmpty()
                || RiskFactorMappings.lookup(RiskFactorMappings.ESTADO_ESTRUCTURAL_MAP, estadoMejorado).isEmpty()) {
            throw new IllegalArgumentException("Configura categorías válidas para la mejora de vivienda");
        }
    }

    public RiskScenario escenario(InterventionMeasure medida) {
        return switch (medida) {
            case MITIGAR -> new RiskScenario(1.0 - reduccionMitigar, 1.0, null, null);
            case REUBICAR -> new RiskScenario(1.0, 1.0 - reduccionReubicar, null, null);
            case MEJORAR -> new RiskScenario(1.0, 1.0,
                    RiskFactorMappings.lookup(RiskFactorMappings.MATERIAL_MAP, materialMejorado).orElseThrow(),
                    RiskFactorMappings.lookup(RiskFactorMappings.ESTADO_ESTRUCTURAL_MAP, estadoMejorado).orElseThrow());
            case VIGILAR, COMUNICAR -> RiskScenario.BASE;
        };
    }
}
