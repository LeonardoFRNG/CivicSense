package com.civicsense.backend.risk.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Mapeos y constantes de normalización del modelo de riesgo.
 *
 * <p>SUPUESTO DE DATOS: los nombres de categorías y umbrales de referencia aquí definidos
 * (por ejemplo, material, estado estructural, SISBÉN y topes de distancia/pendiente)
 * provienen del modelo inicial acordado para el dataset de muestra de Barranquilla.
 * Centralizarlos en esta clase permite ajustarlos fácilmente cuando se integre el esquema
 * definitivo de base de datos / pipeline de datos.</p>
 */
public final class RiskFactorMappings {

    private RiskFactorMappings() {
    }

    /** Valor normalizado neutral aplicado cuando un dato requerido falta o no es reconocible. */
    public static final double VALOR_DATO_FALTANTE = 0.5;

    /** Distancia máxima de referencia al cauce (metros) para normalización lineal inversa en inundación. */
    public static final double DISTANCIA_MAXIMA_CAUCE_METROS = 300.0;

    /** Pendiente máxima de referencia (grados) para normalización lineal en deslizamiento. */
    public static final double PENDIENTE_MAXIMA_GRADOS = 45.0;

    /** Tope de referencia de personas expuestas en el inmueble. */
    public static final double TOPE_PERSONAS_EXPUESTAS = 8.0;

    /** Tope de referencia de eventos previos registrados en el inmueble o entorno inmediato. */
    public static final double TOPE_EVENTOS_PREVIOS = 3.0;

    /** Escala máxima del puntaje final de riesgo. */
    public static final double ESCALA_PUNTAJE = 100.0;

    /** Texto estándar usado cuando un campo de entrada no está disponible. */
    public static final String TEXTO_NO_REGISTRADO = "No registrado";

    /**
     * Mapeo de categorías de nivel de amenaza a valor normalizado [0, 1].
     * Supuesto: categorías textuales ALTA / MEDIA / BAJA.
     */
    public static final Map<String, Double> NIVEL_AMENAZA_MAP = Map.of(
            "ALTA", 1.0,
            "ALTO", 1.0,
            "MEDIA", 0.6,
            "MEDIO", 0.6,
            "BAJA", 0.3,
            "BAJO", 0.3
    );

    /**
     * Mapeo de material predominante del inmueble a valor normalizado [0, 1].
     * Supuesto: PRECARIO (madera/lata/cartón/zinc), MIXTO (bloque sin pañete/mixto), SOLIDO (concreto/ladrillo).
     */
    public static final Map<String, Double> MATERIAL_MAP = Map.of(
            "PRECARIO", 1.0,
            "MIXTO", 0.6,
            "SOLIDO", 0.2,
            "SÓLIDO", 0.2
    );

    /**
     * Mapeo de estado estructural del inmueble a valor normalizado [0, 1].
     * Supuesto: MALO / REGULAR / BUENO.
     */
    public static final Map<String, Double> ESTADO_ESTRUCTURAL_MAP = Map.of(
            "MALO", 1.0,
            "REGULAR", 0.5,
            "BUENO", 0.0
    );

    /**
     * Mapeo de grupo SISBÉN IV a valor normalizado [0, 1].
     * Supuesto: letras principales A, B, C, D.
     */
    public static final Map<String, Double> GRUPO_SISBEN_MAP = Map.of(
            "A", 1.0,
            "B", 0.75,
            "C", 0.5,
            "D", 0.25
    );

    /**
     * Busca el valor normalizado en un mapa usando la clave normalizada en mayúsculas sin espacios laterales.
     */
    public static Optional<Double> lookup(Map<String, Double> mapa, String valorBruto) {
        if (valorBruto == null || valorBruto.isBlank()) {
            return Optional.empty();
        }
        String clave = valorBruto.trim().toUpperCase(Locale.ROOT);
        return Optional.ofNullable(mapa.get(clave));
    }
}
