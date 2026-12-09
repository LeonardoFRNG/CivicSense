package com.civicsense.backend.risk.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class RiskWeightsPropertiesValidationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestRiskConfig.class, RiskWeightsValidator.class);

    @Test
    void arrancaCorrectamenteCuandoLosPesosSumanUno() {
        contextRunner.withPropertyValues(
                "civicsense.risk.version=v1.0",
                "civicsense.risk.weights.nivel-amenaza=0.20",
                "civicsense.risk.weights.distancia-cauce=0.10",
                "civicsense.risk.weights.pendiente=0.10",
                "civicsense.risk.weights.material=0.10",
                "civicsense.risk.weights.estado-estructural=0.10",
                "civicsense.risk.weights.ocupacion-informal=0.05",
                "civicsense.risk.weights.poblacion-vulnerable=0.15",
                "civicsense.risk.weights.grupo-sisben=0.05",
                "civicsense.risk.weights.personas-expuestas=0.10",
                "civicsense.risk.weights.eventos-previos=0.05",
                "civicsense.risk.thresholds.critico=75.0",
                "civicsense.risk.thresholds.alto=50.0",
                "civicsense.risk.thresholds.medio=25.0"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RiskWeightsProperties.class);
        });
    }

    @Test
    void fallaElArranqueCuandoLosPesosNoSumanUno() {
        contextRunner.withPropertyValues(
                "civicsense.risk.version=v1.0",
                "civicsense.risk.weights.nivel-amenaza=0.2001",
                "civicsense.risk.weights.distancia-cauce=0.10",
                "civicsense.risk.weights.pendiente=0.10",
                "civicsense.risk.weights.material=0.10",
                "civicsense.risk.weights.estado-estructural=0.10",
                "civicsense.risk.weights.ocupacion-informal=0.05",
                "civicsense.risk.weights.poblacion-vulnerable=0.15",
                "civicsense.risk.weights.grupo-sisben=0.05",
                "civicsense.risk.weights.personas-expuestas=0.10",
                "civicsense.risk.weights.eventos-previos=0.05",
                "civicsense.risk.thresholds.critico=75.0",
                "civicsense.risk.thresholds.alto=50.0",
                "civicsense.risk.thresholds.medio=25.0"
        ).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("debe ser 1.0");
        });
    }

    @Configuration
    @EnableConfigurationProperties(RiskWeightsProperties.class)
    static class TestRiskConfig {
    }
}
