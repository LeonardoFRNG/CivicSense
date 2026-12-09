package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.FactorContribution;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;

import java.util.List;

/**
 * Puerto de salida para generar una explicación en lenguaje ciudadano a partir del nivel
 * de riesgo y los factores principales, sin exponer datos personales ni de hogares.
 */
public interface ExplanationGenerator {

    ExplanationResult generate(
            RiskLevel nivel,
            HazardType tipoAmenaza,
            List<FactorContribution> topFactores
    );
}
