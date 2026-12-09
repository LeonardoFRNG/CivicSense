package com.civicsense.backend.risk.domain;

import com.civicsense.backend.domain.enums.InterventionMeasure;
import com.civicsense.backend.risk.config.RiskWeightsProperties;
import com.civicsense.backend.risk.config.ZonePlanProperties;
import com.civicsense.backend.risk.port.InMemoryPropertyRiskInputProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskCalculatorTest {

    private RiskWeightsProperties defaultProperties;
    private RiskCalculator calculator;

    @BeforeEach
    void setUp() {
        defaultProperties = new RiskWeightsProperties(
                "v1.0",
                new RiskWeightsProperties.Weights(
                        0.20, 0.10, 0.10,
                        0.10, 0.10, 0.05,
                        0.15, 0.05,
                        0.10, 0.05
                ),
                new RiskWeightsProperties.Thresholds(75.0, 50.0, 25.0)
        );
        calculator = new RiskCalculator(defaultProperties);
    }

    @Test
    void calculoEsReproducibleParaMismaEntradaYPesos() {
        PropertyRiskInput input = new PropertyRiskInput(
                "INM-0123", "Riomar", "Las Flores",
                HazardType.INUNDACION, "ALTA", 35.0, null,
                "PRECARIO", "MALO", true,
                2, 1, 0, 5, "A", 7, 3
        );

        RiskResult primerResultado = calculator.calculate(input);
        RiskResult segundoResultado = calculator.calculate(input);

        assertEquals(primerResultado, segundoResultado);
        assertEquals("v1.0", primerResultado.versionPesos());
    }

    @Test
    void sumaDeContribucionesCoincideConPuntajeSinDistorsionDeRedondeoPrevio() {
        InMemoryPropertyRiskInputProvider provider = new InMemoryPropertyRiskInputProvider();
        List<PropertyRiskInput> inmuebles = provider.findAll(null);

        assertFalse(inmuebles.isEmpty());
        for (PropertyRiskInput inmueble : inmuebles) {
            RiskResult resultado = calculator.calculate(inmueble);
            double sumaContribuciones = resultado.factores().stream()
                    .mapToDouble(FactorContribution::contribucion)
                    .sum();
            assertEquals(resultado.puntaje(), sumaContribuciones, 0.001,
                    "Desajuste entre puntaje y suma de contribuciones para " + inmueble.idInmueble());
        }

        // Verifica explícitamente que 7/8 = 0.875 aporta 8.75 (sin redondear previamente a 0.88 -> 8.80)
        PropertyRiskInput inm0123 = provider.findById("INM-0123").orElseThrow();
        Map<String, FactorContribution> porCodigo = indexarPorCodigo(calculator.calculate(inm0123));
        assertEquals(0.875, porCodigo.get("PERSONAS_EXPUESTAS").valorNormalizado(), 0.0001);
        assertEquals(8.75, porCodigo.get("PERSONAS_EXPUESTAS").contribucion(), 0.001);
        assertEquals(91.78, calculator.calculate(provider.findById("INM-0105").orElseThrow()).puntaje(), 0.001);
    }

    @ParameterizedTest
    @CsvSource({"MITIGAR,72.17", "REUBICAR,77.83", "MEJORAR,73.58", "VIGILAR,91.58", "COMUNICAR,91.58"})
    void calculaCadaEfectoSinModificarLaLineaBase(InterventionMeasure medida, double puntajeEsperado) {
        var inmueble = new InMemoryPropertyRiskInputProvider().findById("INM-0123").orElseThrow();
        var configuracion = new ZonePlanProperties(0.20, 30, 0.50, 1.0, "SOLIDO", "BUENO");
        var base = calculator.calculate(inmueble);
        var escenario = calculator.calculate(inmueble, configuracion.escenario(medida));

        assertEquals(puntajeEsperado, escenario.puntaje(), 0.001);
        assertEquals(escenario.puntaje(),
                escenario.factores().stream().mapToDouble(FactorContribution::contribucion).sum(), 0.001);
        assertTrue(escenario.puntaje() <= base.puntaje());
        assertEquals(base, calculator.calculate(inmueble));
        assertEquals(escenario, calculator.calculate(inmueble, configuracion.escenario(medida)));
        if (medida == InterventionMeasure.MEJORAR) {
            var factores = indexarPorCodigo(escenario);
            assertEquals(0.20, factores.get("MATERIAL").valorNormalizado());
            assertEquals(0.0, factores.get("ESTADO_ESTRUCTURAL").valorNormalizado());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "24.99, BAJO",
            "25.00, MEDIO",
            "49.99, MEDIO",
            "50.00, ALTO",
            "74.99, ALTO",
            "75.00, CRITICO"
    })
    void clasificaNivelesEnLosLimitesExactos(double puntaje, RiskLevel nivelEsperado) {
        assertEquals(nivelEsperado, RiskLevel.fromScore(puntaje, defaultProperties.thresholds()));
    }

    @Test
    void datoFaltanteUsaValorNeutralCeroPuntoCincoYNoLanzaExcepcion() {
        PropertyRiskInput conFaltantes = new PropertyRiskInput(
                "INM-MISS", "Suroriente", "La Luz",
                HazardType.INUNDACION, "MEDIA", null, null,
                null, null, null,
                null, null, null, null, null,
                null, null
        );

        RiskResult resultado = calculator.calculate(conFaltantes);
        Map<String, FactorContribution> porCodigo = indexarPorCodigo(resultado);

        // Todos los factores aplicables faltantes deben quedar en 0.5 y datoFaltante=true
        List<String> aplicablesFaltantes = List.of(
                "DIST_CAUCE", "MATERIAL", "ESTADO_ESTRUCTURAL", "OCUPACION_INFORMAL",
                "POBLACION_VULNERABLE", "GRUPO_SISBEN", "PERSONAS_EXPUESTAS", "EVENTOS_PREVIOS"
        );
        for (String codigo : aplicablesFaltantes) {
            FactorContribution factor = porCodigo.get(codigo);
            assertEquals(0.5, factor.valorNormalizado(), 0.001, "Valor normalizado inesperado en " + codigo);
            assertTrue(factor.datoFaltante(), "Debe marcar datoFaltante=true en " + codigo);
        }

        // PENDIENTE no aplica a INUNDACION aunque sea null: vale 0 y NO se marca como dato faltante
        FactorContribution pendiente = porCodigo.get("PENDIENTE");
        assertEquals(0.0, pendiente.valorNormalizado(), 0.001);
        assertEquals(0.0, pendiente.contribucion(), 0.001);
        assertFalse(pendiente.datoFaltante());
    }

    @Test
    void inundacionAplicaDistCauceYNoPendiente() {
        PropertyRiskInput inundacion = new PropertyRiskInput(
                "INM-INU", "Riomar", "Las Flores",
                HazardType.INUNDACION, "ALTA", 35.0, 30.0,
                "SOLIDO", "BUENO", false,
                0, 0, 0, 4, "D", 4, 1
        );

        RiskResult resultado = calculator.calculate(inundacion);
        Map<String, FactorContribution> porCodigo = indexarPorCodigo(resultado);

        FactorContribution distCauce = porCodigo.get("DIST_CAUCE");
        assertEquals(0.8833, distCauce.valorNormalizado(), 0.0001);
        assertEquals(0.10, distCauce.peso(), 0.001);
        assertEquals(8.83, distCauce.contribucion(), 0.001);

        FactorContribution pendiente = porCodigo.get("PENDIENTE");
        assertEquals(0.0, pendiente.valorNormalizado(), 0.001);
        assertEquals(0.0, pendiente.peso(), 0.001);
        assertEquals(0.0, pendiente.contribucion(), 0.001);

        // El peso de PENDIENTE (0.10) se reasigna a NIVEL_AMENAZA (0.20 + 0.10 = 0.30)
        assertEquals(0.30, porCodigo.get("NIVEL_AMENAZA").peso(), 0.001);
    }

    @Test
    void deslizamientoAplicaPendienteYNoDistCauce() {
        PropertyRiskInput deslizamiento = new PropertyRiskInput(
                "INM-DES", "Suroccidente", "El Bosque",
                HazardType.DESLIZAMIENTO, "ALTA", 15.0, 22.5,
                "SOLIDO", "BUENO", false,
                0, 0, 0, 4, "D", 4, 1
        );

        RiskResult resultado = calculator.calculate(deslizamiento);
        Map<String, FactorContribution> porCodigo = indexarPorCodigo(resultado);

        FactorContribution pendiente = porCodigo.get("PENDIENTE");
        assertEquals(0.50, pendiente.valorNormalizado(), 0.001);
        assertEquals(0.10, pendiente.peso(), 0.001);
        assertEquals(5.0, pendiente.contribucion(), 0.001);

        FactorContribution distCauce = porCodigo.get("DIST_CAUCE");
        assertEquals(0.0, distCauce.valorNormalizado(), 0.001);
        assertEquals(0.0, distCauce.peso(), 0.001);
        assertEquals(0.0, distCauce.contribucion(), 0.001);

        // El peso de DIST_CAUCE (0.10) se reasigna a NIVEL_AMENAZA (0.20 + 0.10 = 0.30)
        assertEquals(0.30, porCodigo.get("NIVEL_AMENAZA").peso(), 0.001);
    }

    @Test
    void incendioNoAplicaFactoresDeSitioYReasignaPesoANivelAmenaza() {
        PropertyRiskInput incendio = new PropertyRiskInput(
                "INM-INC", "Suroccidente", "La Pradera",
                HazardType.INCENDIO, "ALTA", 20.0, 35.0,
                "PRECARIO", "MALO", true,
                2, 2, 0, 4, "A", 8, 3
        );

        RiskResult resultado = calculator.calculate(incendio);
        Map<String, FactorContribution> porCodigo = indexarPorCodigo(resultado);

        FactorContribution distCauce = porCodigo.get("DIST_CAUCE");
        FactorContribution pendiente = porCodigo.get("PENDIENTE");
        FactorContribution nivelAmenaza = porCodigo.get("NIVEL_AMENAZA");

        assertEquals(0.0, distCauce.valorNormalizado(), 0.001);
        assertEquals(0.0, distCauce.peso(), 0.001);
        assertEquals(0.0, distCauce.contribucion(), 0.001);

        assertEquals(0.0, pendiente.valorNormalizado(), 0.001);
        assertEquals(0.0, pendiente.peso(), 0.001);
        assertEquals(0.0, pendiente.contribucion(), 0.001);

        assertEquals(0.40, nivelAmenaza.peso(), 0.001);
        assertEquals(40.0, nivelAmenaza.contribucion(), 0.001);
        assertEquals(100.0, resultado.puntaje(), 0.001);
        assertEquals(RiskLevel.CRITICO, resultado.nivel());
    }

    @Test
    void factoresSeDevuelvenOrdenadosPorContribucionDescendente() {
        PropertyRiskInput input = new PropertyRiskInput(
                "INM-ORD", "Riomar", "Las Flores",
                HazardType.INUNDACION, "ALTA", 35.0, null,
                "MIXTO", "REGULAR", false,
                1, 1, 0, 4, "B", 4, 1
        );

        RiskResult resultado = calculator.calculate(input);
        List<FactorContribution> factores = resultado.factores();
        for (int i = 0; i < factores.size() - 1; i++) {
            assertTrue(factores.get(i).contribucion() >= factores.get(i + 1).contribucion(),
                    "Los factores no están ordenados de forma descendente en índice " + i);
        }
    }

    private static Map<String, FactorContribution> indexarPorCodigo(RiskResult resultado) {
        return resultado.factores().stream()
                .collect(Collectors.toMap(FactorContribution::codigo, Function.identity()));
    }
}
