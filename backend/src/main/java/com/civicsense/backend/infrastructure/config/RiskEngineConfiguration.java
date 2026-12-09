package com.civicsense.backend.infrastructure.config;

import com.civicsense.backend.domain.service.RiskEngine;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RiskEngineConfiguration {
    @Bean
    RiskEngine riskEngine(
            @Value("${civicsense.risk.weights.hazard}") BigDecimal hazard,
            @Value("${civicsense.risk.weights.physical-vulnerability}") BigDecimal physicalVulnerability,
            @Value("${civicsense.risk.weights.social-vulnerability}") BigDecimal socialVulnerability,
            @Value("${civicsense.risk.weights.exposure}") BigDecimal exposure) {
        return new RiskEngine(new RiskEngine.Weights(hazard, physicalVulnerability, socialVulnerability, exposure));
    }
}
