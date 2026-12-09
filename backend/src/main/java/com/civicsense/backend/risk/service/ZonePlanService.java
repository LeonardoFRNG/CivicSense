package com.civicsense.backend.risk.service;

import com.civicsense.backend.domain.enums.InterventionMeasure;
import com.civicsense.backend.risk.config.ZonePlanProperties;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.PropertyRiskInput;
import com.civicsense.backend.risk.domain.RiskCalculator;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.port.PropertyRiskInputProvider;
import com.civicsense.backend.risk.port.PropertyRiskQuery;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.stream.Collectors;

import static com.civicsense.backend.domain.enums.InterventionMeasure.COMUNICAR;
import static com.civicsense.backend.domain.enums.InterventionMeasure.MITIGAR;
import static com.civicsense.backend.domain.enums.InterventionMeasure.REUBICAR;
import static com.civicsense.backend.domain.enums.InterventionMeasure.VIGILAR;
import static com.civicsense.backend.risk.domain.RiskLevel.CRITICO;

@Service
public class ZonePlanService {
    private final PropertyRiskInputProvider inputProvider;
    private final RiskCalculator calculator;
    private final ZonePlanProperties properties;

    public ZonePlanService(PropertyRiskInputProvider inputProvider, RiskCalculator calculator,
                           ZonePlanProperties properties) {
        this.inputProvider = inputProvider;
        this.calculator = calculator;
        this.properties = properties;
    }

    public List<ZoneIntervention> generate(String zona) {
        var porZona = inputProvider.findAll(new PropertyRiskQuery(zona, null, null)).stream()
                .map(inmueble -> new AssessedProperty(inmueble, calculator.calculate(inmueble)))
                .collect(Collectors.groupingBy(item -> item.inmueble().idZona()));

        var prioridades = porZona.values().stream()
                .map(this::evaluarZona)
                .sorted(Comparator.comparing(ZoneAssessment::nivel)
                        .thenComparing(Comparator.comparingLong(
                                (ZoneAssessment item) -> item.cobertura().vulnerables()).reversed())
                        .thenComparing(Comparator.comparingDouble(ZoneAssessment::puntajeMaximo).reversed())
                        .thenComparing(ZoneAssessment::idZona))
                .toList();

        var plan = new ArrayList<ZoneIntervention>(prioridades.size());
        for (var item : prioridades) {
            var impacto = item.impacto();
            plan.add(new ZoneIntervention(item.zona(), item.regla().medida(), item.nivel(), plan.size() + 1,
                    item.regla().descripcion(), item.cobertura(), item.idZona(), item.amenaza(), item.barrios(),
                    item.medidas(), impacto.criticosAntes(), impacto.criticosDespues(), impacto.personasAntes(),
                    impacto.personasDespues()));
        }
        return List.copyOf(plan);
    }

    public PlanSummary summarize(String zona) {
        var plan = generate(zona);
        long criticosAntes = 0;
        long criticosDespues = 0;
        long personasAntes = 0;
        long personasDespues = 0;
        for (var item : plan) {
            criticosAntes += item.criticosAntes();
            criticosDespues += item.criticosDespues();
            personasAntes += item.personasAntes();
            personasDespues += item.personasDespues();
        }
        return new PlanSummary(plan.size(), criticosAntes, criticosDespues, personasAntes, personasDespues,
                criticosAntes - criticosDespues, personasAntes - personasDespues);
    }

    private ZoneAssessment evaluarZona(List<AssessedProperty> inmuebles) {
        var mayorRiesgo = inmuebles.stream()
                .min(Comparator.comparingDouble((AssessedProperty item) -> item.riesgo().puntaje()).reversed()
                        .thenComparing(item -> item.inmueble().idInmueble()))
                .orElseThrow();
        var nivel = mayorRiesgo.riesgo().nivel();
        var inmueble = mayorRiesgo.inmueble();
        var amenaza = inmueble.tipoAmenaza();
        var cubiertos = inmuebles.stream().filter(item -> item.riesgo().nivel() == nivel).toList();
        var intervenciones = new EnumMap<InterventionMeasure, List<AssessedProperty>>(InterventionMeasure.class);
        var regla = reglaPara(amenaza, nivel, cubiertos, inmuebles.size());
        int criticosDespues = 0;
        long personasDespues = 0;
        for (var item : cubiertos) {
            var medida = medidaPara(item.inmueble(), regla.medida(), nivel);
            intervenciones.computeIfAbsent(medida, key -> new ArrayList<>()).add(item);
            var escenario = calculator.calculate(item.inmueble(), properties.escenario(medida));
            if (escenario.nivel() == CRITICO) {
                criticosDespues++;
                personasDespues += conteo(item.inmueble().totalPersonas());
            }
        }

        var cobertura = cobertura(cubiertos);
        var impacto = new Impact(nivel == CRITICO ? cobertura.inmuebles() : 0, criticosDespues,
                nivel == CRITICO ? cobertura.personas() : 0, personasDespues);
        var barrios = cubiertos.stream().map(item -> item.inmueble().barrio())
                .filter(barrio -> barrio != null && !barrio.isBlank()).distinct().sorted().toList();
        var medidas = intervenciones.entrySet().stream()
                .map(entry -> new MeasureCoverage(entry.getKey(), cobertura(entry.getValue()))).toList();
        return new ZoneAssessment(inmueble.idZona(), inmueble.zona(), amenaza, nivel, mayorRiesgo.riesgo().puntaje(),
                cobertura, barrios, regla, medidas, impacto);
    }

    private Rule reglaPara(HazardType amenaza, RiskLevel nivel, List<AssessedProperty> cubiertos, int total) {
        if (nivel == RiskLevel.MEDIO || nivel == RiskLevel.BAJO) {
            return new Rule(COMUNICAR, "Riesgo medio o bajo: informar medidas de prevención.");
        }
        if (amenaza == HazardType.INCENDIO) {
            return new Rule(VIGILAR, "Incendio: vigilar la zona y evaluar el mantenimiento de la franja cortafuego.");
        }
        if (nivel == RiskLevel.ALTO) {
            return new Rule(VIGILAR, "Hay inmuebles de riesgo alto sin críticos: programar seguimiento.");
        }
        if (amenaza == HazardType.INUNDACION) {
            return new Rule(MITIGAR, "Inundación con críticos: mitigar y evaluar reubicación para críticos a "
                    + properties.distanciaReubicacionCauceMetros() + " m o menos del cauce.");
        }
        if ((double) cubiertos.size() / total >= properties.proporcionCriticosDeslizamiento()
                && cubiertos.stream().anyMatch(item -> Boolean.TRUE.equals(item.inmueble().ocupacionInformal()))) {
            return new Rule(REUBICAR, "Deslizamiento con proporción de críticos igual o superior a "
                    + properties.proporcionCriticosDeslizamiento()
                    + ": evaluar reubicación de los críticos informales y mitigar el resto de críticos.");
        }
        return new Rule(MITIGAR, "Deslizamiento: mitigar los críticos que no cumplen la regla de reubicación.");
    }

    private InterventionMeasure medidaPara(PropertyRiskInput inmueble, InterventionMeasure principal, RiskLevel nivel) {
        if (nivel == CRITICO && inmueble.tipoAmenaza() == HazardType.INUNDACION && principal == MITIGAR
                && inmueble.distanciaCauceMetros() != null && inmueble.distanciaCauceMetros() >= 0
                && inmueble.distanciaCauceMetros() <= properties.distanciaReubicacionCauceMetros()) {
            return REUBICAR;
        }
        if (principal == REUBICAR && !Boolean.TRUE.equals(inmueble.ocupacionInformal())) {
            return MITIGAR;
        }
        return principal;
    }

    private static Coverage cobertura(List<AssessedProperty> inmuebles) {
        long personas = 0;
        long vulnerables = 0;
        for (var item : inmuebles) {
            var datos = item.inmueble();
            int residentes = conteo(datos.totalPersonas());
            long gruposVulnerables = (long) conteo(datos.menoresDeCinco()) + conteo(datos.adultosMayores())
                    + conteo(datos.personasConDiscapacidad());
            personas += residentes;
            vulnerables += Math.min(gruposVulnerables, residentes);
        }
        return new Coverage(inmuebles.size(), personas, vulnerables);
    }

    private static int conteo(Integer valor) {
        return valor == null ? 0 : Math.max(valor, 0);
    }

    private record AssessedProperty(PropertyRiskInput inmueble, RiskResult riesgo) {}

    private record ZoneAssessment(String idZona, String zona, HazardType amenaza, RiskLevel nivel, double puntajeMaximo,
                                  Coverage cobertura, List<String> barrios, Rule regla, List<MeasureCoverage> medidas,
                                  Impact impacto) {}

    private record Rule(InterventionMeasure medida, String descripcion) {}

    private record Impact(int criticosAntes, int criticosDespues, long personasAntes, long personasDespues) {}

    public record ZoneIntervention(String zona, InterventionMeasure medida, RiskLevel nivel, int orden, String regla,
                                   Coverage cobertura, String idZona, HazardType tipoAmenaza, List<String> barriosCubiertos,
                                   List<MeasureCoverage> medidas, int criticosAntes, int criticosDespues,
                                   long personasAntes, long personasDespues) {}

    public record Coverage(int inmuebles, long personas, long vulnerables) {}

    public record MeasureCoverage(InterventionMeasure medida, Coverage cobertura) {}

    public record PlanSummary(int zonas, long criticosAntes, long criticosDespues, long personasAntes, long personasDespues,
                              long reduccionCriticos, long reduccionPersonas) {}
}
