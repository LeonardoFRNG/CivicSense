package com.civicsense.backend.risk.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Validador de arranque que verifica que los pesos de {@link RiskWeightsProperties}
 * sumen 1.0 y que los umbrales de nivel sean consistentes.
 */
@Component
public class RiskWeightsValidator implements InitializingBean {

    private final RiskWeightsProperties properties;

    public RiskWeightsValidator(RiskWeightsProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        properties.validateConsistency();
    }
}
