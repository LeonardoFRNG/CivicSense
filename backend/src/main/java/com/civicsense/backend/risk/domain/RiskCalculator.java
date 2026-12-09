package com.civicsense.backend.risk.domain;

import com.civicsense.backend.risk.config.RiskWeightsProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Calculador puro y determinista del riesgo territorial por inmueble.
 *
 * <p>No accede a base de datos ni utiliza IA generativa ni aleatoriedad: ante la misma entrada
 * ({@link PropertyRiskInput}) y los mismos pesos ({@link RiskWeightsProperties}), produce
 * exactamente el mismo puntaje, nivel y desglose de factores.</p>
 *
 * <p><b>Regla de redondeo:</b> el valor normalizado conserva hasta 4 decimales para evitar
 * distorsiones previas. El puntaje se redondea a dos decimales después de sumar los aportes.
 * Los centésimos se distribuyen por mayor resto para que los aportes publicados sumen el puntaje.</p>
 *
 * <p><b>Regla de factores de sitio según tipo de amenaza:</b>
 * <ul>
 *   <li>{@link HazardType#INUNDACION}: aplica {@code DIST_CAUCE}; {@code PENDIENTE} no aplica
 *       (vale 0) y su peso configurado se reasigna a {@code NIVEL_AMENAZA}.</li>
 *   <li>{@link HazardType#DESLIZAMIENTO}: aplica {@code PENDIENTE}; {@code DIST_CAUCE} no aplica
 *       (vale 0) y su peso configurado se reasigna a {@code NIVEL_AMENAZA}.</li>
 *   <li>{@link HazardType#INCENDIO}: no aplica ninguno de los dos factores de sitio; tanto
 *       {@code DIST_CAUCE} como {@code PENDIENTE} valen 0 y sus pesos se reasignan a
 *       {@code NIVEL_AMENAZA} (0.40 en total con los pesos base).</li>
 * </ul>
 * De este modo, el bloque {@code AMENAZA} conserva siempre el peso efectivo total de 0.40 y los
 * pesos activos suman 1.00 para cualquier amenaza.</p>
 */
@Component
public class RiskCalculator {

    private static final int ESCALA_CONTRIBUCION = 2;
    private static final int ESCALA_NORMALIZADO = 4;

    private final RiskWeightsProperties properties;

    public RiskCalculator(RiskWeightsProperties properties) {
        this.properties = Objects.requireNonNull(properties, "Las propiedades de riesgo son obligatorias");
    }

    /**
     * Calcula el riesgo explicable de un inmueble aplicando el modelo aditivo ponderado.
     */
    public RiskResult calculate(PropertyRiskInput input) {
        return calculate(input, RiskScenario.BASE);
    }

    /** Evalúa la misma entrada con los efectos medibles de una intervención. */
    public RiskResult calculate(PropertyRiskInput input, RiskScenario escenario) {
        Objects.requireNonNull(input, "Los datos del inmueble son obligatorios");
        if (input.idInmueble() == null || input.idInmueble().isBlank()) {
            throw new IllegalArgumentException("El identificador del inmueble es obligatorio");
        }
        HazardType amenaza = Objects.requireNonNull(input.tipoAmenaza(), "El tipo de amenaza es obligatorio");

        RiskWeightsProperties.Weights pesos = properties.weights();

        // Determinar pesos efectivos en el grupo AMENAZA según el tipo de amenaza
        boolean aplicaDistCauce = amenaza == HazardType.INUNDACION;
        boolean aplicaPendiente = amenaza == HazardType.DESLIZAMIENTO;

        double pesoDistCauce = aplicaDistCauce ? pesos.distanciaCauce() : 0.0;
        double pesoPendiente = aplicaPendiente ? pesos.pendiente() : 0.0;
        double pesoNivelAmenaza = BigDecimal.valueOf(pesos.nivelAmenaza())
                .add(BigDecimal.valueOf(aplicaDistCauce ? 0.0 : pesos.distanciaCauce()))
                .add(BigDecimal.valueOf(aplicaPendiente ? 0.0 : pesos.pendiente()))
                .doubleValue();

        List<FactorContribution> factores = new ArrayList<>(10);

        // 1. Grupo AMENAZA
        factores.add(evaluarCategorico(
                FactorCode.NIVEL_AMENAZA,
                input.nivelAmenaza(),
                RiskFactorMappings.NIVEL_AMENAZA_MAP,
                pesoNivelAmenaza
        ));
        factores.add(evaluarDistanciaCauce(input.distanciaCauceMetros(), aplicaDistCauce, amenaza, pesoDistCauce));
        factores.add(evaluarPendiente(input.pendienteGrados(), aplicaPendiente, amenaza, pesoPendiente));

        // 2. Grupo VULNERABILIDAD FÍSICA
        factores.add(evaluarCategorico(
                FactorCode.MATERIAL,
                input.material(),
                RiskFactorMappings.MATERIAL_MAP,
                pesos.material()
        ));
        factores.add(evaluarCategorico(
                FactorCode.ESTADO_ESTRUCTURAL,
                input.estadoEstructural(),
                RiskFactorMappings.ESTADO_ESTRUCTURAL_MAP,
                pesos.estadoEstructural()
        ));
        factores.add(evaluarOcupacionInformal(input.ocupacionInformal(), pesos.ocupacionInformal()));

        // 3. Grupo VULNERABILIDAD SOCIAL
        factores.add(evaluarPoblacionVulnerable(
                input.menoresDeCinco(),
                input.adultosMayores(),
                input.personasConDiscapacidad(),
                input.totalPersonas(),
                pesos.poblacionVulnerable()
        ));
        factores.add(evaluarCategorico(
                FactorCode.GRUPO_SISBEN,
                input.grupoSisben(),
                RiskFactorMappings.GRUPO_SISBEN_MAP,
                pesos.grupoSisben()
        ));

        // 4. Grupo EXPOSICIÓN
        factores.add(evaluarPersonasExpuestas(input.personasExpuestas(), pesos.personasExpuestas()));
        factores.add(evaluarEventosPrevios(input.eventosPrevios(), pesos.eventosPrevios()));

        if (!RiskScenario.BASE.equals(escenario)) {
            factores.replaceAll(factor -> aplicarEscenario(factor, escenario));
        }
        BigDecimal total = factores.stream()
                .map(factor -> BigDecimal.valueOf(factor.contribucion()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(ESCALA_CONTRIBUCION, RoundingMode.HALF_UP);
        double puntaje = total.doubleValue();
        List<FactorContribution> factoresOrdenados = distribuirCentesimos(factores, total);

        RiskLevel nivel = RiskLevel.fromScore(puntaje, properties.thresholds());

        return new RiskResult(
                input.idInmueble(),
                input.zona(),
                input.barrio(),
                puntaje,
                nivel,
                properties.version(),
                amenaza,
                factoresOrdenados,
                input.idZona(),
                input.construccionNueva()
        );
    }

    private static FactorContribution aplicarEscenario(FactorContribution factor, RiskScenario escenario) {
        double aporte = factor.contribucion();
        double normalizado = factor.valorNormalizado();
        if (factor.grupo() == FactorGroup.AMENAZA) {
            aporte *= escenario.factorAmenaza();
        } else if (factor.grupo() == FactorGroup.EXPOSICION) {
            aporte *= escenario.factorExposicion();
        } else if (factor.codigo().equals(FactorCode.MATERIAL.codigo()) && escenario.materialMaximo() != null) {
            normalizado = Math.min(normalizado, escenario.materialMaximo());
            aporte = Math.min(aporte, escenario.materialMaximo() * factor.peso() * 100.0);
        } else if (factor.codigo().equals(FactorCode.ESTADO_ESTRUCTURAL.codigo()) && escenario.estadoMaximo() != null) {
            normalizado = Math.min(normalizado, escenario.estadoMaximo());
            aporte = Math.min(aporte, escenario.estadoMaximo() * factor.peso() * 100.0);
        }
        return new FactorContribution(factor.codigo(), factor.nombre(), factor.grupo(), factor.valorOriginal(),
                normalizado, factor.peso(), aporte, factor.datoFaltante());
    }

    private FactorContribution evaluarCategorico(
            FactorCode code,
            String valorBruto,
            java.util.Map<String, Double> mapa,
            double peso
    ) {
        if (valorBruto == null || valorBruto.isBlank()) {
            return construirFactor(code, RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        var encontrado = RiskFactorMappings.lookup(mapa, valorBruto);
        if (encontrado.isEmpty()) {
            return construirFactor(code, valorBruto.trim() + " (no reconocido)",
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        return construirFactor(code, valorBruto.trim().toUpperCase(Locale.ROOT),
                encontrado.get(), peso, false);
    }

    private FactorContribution evaluarDistanciaCauce(
            Double distanciaMetros,
            boolean aplica,
            HazardType amenaza,
            double pesoEfectivo
    ) {
        if (!aplica) {
            return construirFactor(FactorCode.DIST_CAUCE,
                    "No aplica (" + amenaza.name() + ")", 0.0, 0.0, false);
        }
        if (distanciaMetros == null || Double.isNaN(distanciaMetros) || distanciaMetros < 0) {
            return construirFactor(FactorCode.DIST_CAUCE,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, pesoEfectivo, true);
        }
        double ratio = Math.min(distanciaMetros / RiskFactorMappings.DISTANCIA_MAXIMA_CAUCE_METROS, 1.0);
        double normalizado = 1.0 - ratio;
        String original = crearFormatoNumero().format(distanciaMetros) + " m";
        return construirFactor(FactorCode.DIST_CAUCE, original, normalizado, pesoEfectivo, false);
    }

    private FactorContribution evaluarPendiente(
            Double pendienteGrados,
            boolean aplica,
            HazardType amenaza,
            double pesoEfectivo
    ) {
        if (!aplica) {
            return construirFactor(FactorCode.PENDIENTE,
                    "No aplica (" + amenaza.name() + ")", 0.0, 0.0, false);
        }
        if (pendienteGrados == null || Double.isNaN(pendienteGrados) || pendienteGrados < 0) {
            return construirFactor(FactorCode.PENDIENTE,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, pesoEfectivo, true);
        }
        double normalizado = Math.min(pendienteGrados / RiskFactorMappings.PENDIENTE_MAXIMA_GRADOS, 1.0);
        String original = crearFormatoNumero().format(pendienteGrados) + "°";
        return construirFactor(FactorCode.PENDIENTE, original, normalizado, pesoEfectivo, false);
    }

    private FactorContribution evaluarOcupacionInformal(Boolean ocupacionInformal, double peso) {
        if (ocupacionInformal == null) {
            return construirFactor(FactorCode.OCUPACION_INFORMAL,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        return construirFactor(
                FactorCode.OCUPACION_INFORMAL,
                ocupacionInformal ? "Sí" : "No",
                ocupacionInformal ? 1.0 : 0.0,
                peso,
                false
        );
    }

    private FactorContribution evaluarPoblacionVulnerable(
            Integer menoresDeCinco,
            Integer adultosMayores,
            Integer personasConDiscapacidad,
            Integer totalPersonas,
            double peso
    ) {
        if (menoresDeCinco == null || adultosMayores == null || personasConDiscapacidad == null
                || totalPersonas == null || totalPersonas <= 0
                || menoresDeCinco < 0 || adultosMayores < 0 || personasConDiscapacidad < 0) {
            return construirFactor(FactorCode.POBLACION_VULNERABLE,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        int vulnerables = menoresDeCinco + adultosMayores + personasConDiscapacidad;
        double normalizado = Math.min((double) vulnerables / totalPersonas, 1.0);
        String original = vulnerables + " de " + totalPersonas + " personas";
        return construirFactor(FactorCode.POBLACION_VULNERABLE, original, normalizado, peso, false);
    }

    private FactorContribution evaluarPersonasExpuestas(Integer personasExpuestas, double peso) {
        if (personasExpuestas == null || personasExpuestas < 0) {
            return construirFactor(FactorCode.PERSONAS_EXPUESTAS,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        double normalizado = Math.min(personasExpuestas / RiskFactorMappings.TOPE_PERSONAS_EXPUESTAS, 1.0);
        String original = personasExpuestas + (personasExpuestas == 1 ? " persona" : " personas");
        return construirFactor(FactorCode.PERSONAS_EXPUESTAS, original, normalizado, peso, false);
    }

    private FactorContribution evaluarEventosPrevios(Integer eventosPrevios, double peso) {
        if (eventosPrevios == null || eventosPrevios < 0) {
            return construirFactor(FactorCode.EVENTOS_PREVIOS,
                    RiskFactorMappings.TEXTO_NO_REGISTRADO,
                    RiskFactorMappings.VALOR_DATO_FALTANTE, peso, true);
        }
        double normalizado = Math.min(eventosPrevios / RiskFactorMappings.TOPE_EVENTOS_PREVIOS, 1.0);
        String original = eventosPrevios + (eventosPrevios == 1 ? " evento" : " eventos");
        return construirFactor(FactorCode.EVENTOS_PREVIOS, original, normalizado, peso, false);
    }

    private FactorContribution construirFactor(
            FactorCode code,
            String valorOriginal,
            double valorNormalizadoBruto,
            double pesoEfectivo,
            boolean datoFaltante
    ) {
        double clamped = Math.max(0.0, Math.min(1.0, valorNormalizadoBruto));
        BigDecimal valorNormalizadoBd = BigDecimal.valueOf(clamped)
                .setScale(ESCALA_NORMALIZADO, RoundingMode.HALF_UP);
        BigDecimal contribucionBd = BigDecimal.valueOf(clamped)
                .multiply(BigDecimal.valueOf(pesoEfectivo))
                .multiply(BigDecimal.valueOf(RiskFactorMappings.ESCALA_PUNTAJE));

        return new FactorContribution(
                code.codigo(),
                code.nombre(),
                code.grupo(),
                valorOriginal,
                valorNormalizadoBd.doubleValue(),
                pesoEfectivo,
                contribucionBd.doubleValue(),
                datoFaltante
        );
    }

    private static List<FactorContribution> distribuirCentesimos(List<FactorContribution> factores, BigDecimal total) {
        BigDecimal sumaTruncada = factores.stream()
                .map(RiskCalculator::truncar)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int pendientes = total.subtract(sumaTruncada).movePointRight(ESCALA_CONTRIBUCION).intValueExact();
        factores.sort(Comparator.<FactorContribution, BigDecimal>comparing(factor ->
                BigDecimal.valueOf(factor.contribucion()).subtract(truncar(factor))).reversed()
                .thenComparing(FactorContribution::codigo));

        var publicados = new ArrayList<FactorContribution>(factores.size());
        for (int i = 0; i < factores.size(); i++) {
            var factor = factores.get(i);
            BigDecimal aporte = truncar(factor);
            if (i < pendientes) {
                aporte = aporte.add(BigDecimal.ONE.movePointLeft(ESCALA_CONTRIBUCION));
            }
            publicados.add(new FactorContribution(factor.codigo(), factor.nombre(), factor.grupo(),
                    factor.valorOriginal(), factor.valorNormalizado(), factor.peso(), aporte.doubleValue(),
                    factor.datoFaltante()));
        }
        publicados.sort(Comparator.comparingDouble(FactorContribution::contribucion).reversed()
                .thenComparing(FactorContribution::codigo));
        return List.copyOf(publicados);
    }

    private static BigDecimal truncar(FactorContribution factor) {
        return BigDecimal.valueOf(factor.contribucion()).setScale(ESCALA_CONTRIBUCION, RoundingMode.DOWN);
    }

    private static DecimalFormat crearFormatoNumero() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        DecimalFormat df = new DecimalFormat("0.##", symbols);
        df.setGroupingUsed(false);
        return df;
    }
}
