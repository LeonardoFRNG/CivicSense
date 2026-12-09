package com.civicsense.backend.risk.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.stream.DoubleStream;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propiedades de configuración del modelo aditivo de riesgo bajo el prefijo {@code civicsense.risk}.
 * La validación de suma de pesos y coherencia de cortes se ejecuta
 * al arranque mediante {@link RiskWeightsValidator}.
 */
@Validated
@ConfigurationProperties(prefix = "civicsense.risk")
public record RiskWeightsProperties(
        @NotBlank(message = "La versión de pesos (civicsense.risk.version) es obligatoria")
        String version,
        @NotNull(message = "El bloque civicsense.risk.weights es obligatorio")
        @Valid
        Weights weights,
        @NotNull(message = "El bloque civicsense.risk.thresholds es obligatorio")
        @Valid
        Thresholds thresholds
) {

    /**
     * Pesos base por factor (en escala 0.0 a 1.0). La suma total debe ser 1.0.
     */
    public record Weights(
            double nivelAmenaza,
            double distanciaCauce,
            double pendiente,
            double material,
            double estadoEstructural,
            double ocupacionInformal,
            double poblacionVulnerable,
            double grupoSisben,
            double personasExpuestas,
            double eventosPrevios
    ) {
        public BigDecimal sumaTotal() {
            return DoubleStream.of(nivelAmenaza, distanciaCauce, pendiente, material, estadoEstructural,
                            ocupacionInformal, poblacionVulnerable, grupoSisben, personasExpuestas, eventosPrevios)
                    .mapToObj(BigDecimal::valueOf)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    /**
     * Cortes de clasificación de nivel de riesgo (sobre escala 0 a 100).
     */
    public record Thresholds(
            double critico,
            double alto,
            double medio
    ) {
    }

    /**
     * Valida la integridad matemática de pesos y cortes; lanza {@link IllegalStateException}
     * con un mensaje claro si la configuración es inválida.
     */
    public void validateConsistency() {
        Weights w = this.weights;
        validarPeso("nivelAmenaza", w.nivelAmenaza());
        validarPeso("distanciaCauce", w.distanciaCauce());
        validarPeso("pendiente", w.pendiente());
        validarPeso("material", w.material());
        validarPeso("estadoEstructural", w.estadoEstructural());
        validarPeso("ocupacionInformal", w.ocupacionInformal());
        validarPeso("poblacionVulnerable", w.poblacionVulnerable());
        validarPeso("grupoSisben", w.grupoSisben());
        validarPeso("personasExpuestas", w.personasExpuestas());
        validarPeso("eventosPrevios", w.eventosPrevios());

        BigDecimal suma = w.sumaTotal();
        if (suma.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalStateException(
                    "La suma de los pesos en civicsense.risk.weights debe ser 1.0, pero fue: " + suma);
        }

        Thresholds t = this.thresholds;
        if (!(0.0 < t.medio() && t.medio() < t.alto() && t.alto() < t.critico() && t.critico() <= 100.0)) {
            throw new IllegalStateException(
                    "Los cortes en civicsense.risk.thresholds deben cumplir 0 < medio < alto < critico <= 100");
        }
    }

    private static void validarPeso(String nombre, double valor) {
        if (Double.isNaN(valor) || Double.isInfinite(valor) || valor < 0.0 || valor > 1.0) {
            throw new IllegalStateException(
                    "El peso '" + nombre + "' debe estar entre 0.0 y 1.0, pero fue: " + valor);
        }
    }
}
