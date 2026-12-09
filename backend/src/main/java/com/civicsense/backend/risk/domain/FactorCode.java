package com.civicsense.backend.risk.domain;

/**
 * Catálogo de factores evaluados por el modelo de riesgo explicable.
 */
public enum FactorCode {
    NIVEL_AMENAZA("NIVEL_AMENAZA", "Nivel de amenaza", FactorGroup.AMENAZA),
    DIST_CAUCE("DIST_CAUCE", "Distancia al cauce", FactorGroup.AMENAZA),
    PENDIENTE("PENDIENTE", "Pendiente del terreno", FactorGroup.AMENAZA),
    MATERIAL("MATERIAL", "Material de construcción", FactorGroup.VULNERABILIDAD_FISICA),
    ESTADO_ESTRUCTURAL("ESTADO_ESTRUCTURAL", "Estado estructural", FactorGroup.VULNERABILIDAD_FISICA),
    OCUPACION_INFORMAL("OCUPACION_INFORMAL", "Ocupación informal", FactorGroup.VULNERABILIDAD_FISICA),
    POBLACION_VULNERABLE("POBLACION_VULNERABLE", "Población vulnerable", FactorGroup.VULNERABILIDAD_SOCIAL),
    GRUPO_SISBEN("GRUPO_SISBEN", "Grupo SISBÉN", FactorGroup.VULNERABILIDAD_SOCIAL),
    PERSONAS_EXPUESTAS("PERSONAS_EXPUESTAS", "Personas expuestas", FactorGroup.EXPOSICION),
    EVENTOS_PREVIOS("EVENTOS_PREVIOS", "Eventos previos registrados", FactorGroup.EXPOSICION);

    private final String codigo;
    private final String nombre;
    private final FactorGroup grupo;

    FactorCode(String codigo, String nombre, FactorGroup grupo) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.grupo = grupo;
    }

    public String codigo() {
        return codigo;
    }

    public String nombre() {
        return nombre;
    }

    public FactorGroup grupo() {
        return grupo;
    }
}
