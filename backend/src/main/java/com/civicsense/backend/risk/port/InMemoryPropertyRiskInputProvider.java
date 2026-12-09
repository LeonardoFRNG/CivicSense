package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.PropertyRiskInput;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Implementación en memoria de {@link PropertyRiskInputProvider} con 10 inmuebles de ejemplo
 * representativos de distintas zonas de Barranquilla (inundación, deslizamiento, incendio y
 * registros con datos faltantes) para permitir pruebas y desarrollo sin base de datos.
 *
 * <p>TODO: Reemplazar esta implementación en memoria por una implementación respaldada por
 * JPA/PostGIS cuando exista el esquema definitivo en {@code database/}.</p>
 */
@Repository
@Profile("risk-fixtures")
public class InMemoryPropertyRiskInputProvider implements PropertyRiskInputProvider {

    private final List<PropertyRiskInput> inmuebles = List.of(
            // 1. Inundación crítica en Las Flores (cerca del cauce, vivienda precaria)
            new PropertyRiskInput(
                    "INM-0123",
                    "Riomar",
                    "Las Flores",
                    HazardType.INUNDACION,
                    "ALTA",
                    35.0,
                    null,
                    "PRECARIO",
                    "MALO",
                    true,
                    2, 1, 0, 5,
                    "A",
                    7,
                    3
            ),
            // 2. Inundación alta en La Bendición de Dios
            new PropertyRiskInput(
                    "INM-0102",
                    "Norte-Centro Histórico",
                    "La Bendición de Dios",
                    HazardType.INUNDACION,
                    "ALTA",
                    60.0,
                    null,
                    "MIXTO",
                    "REGULAR",
                    true,
                    1, 1, 0, 4,
                    "A",
                    5,
                    2
            ),
            // 3. Inundación media en Rebolo
            new PropertyRiskInput(
                    "INM-0103",
                    "Suroriente",
                    "Rebolo",
                    HazardType.INUNDACION,
                    "MEDIA",
                    140.0,
                    null,
                    "SOLIDO",
                    "REGULAR",
                    false,
                    1, 0, 0, 4,
                    "C",
                    4,
                    1
            ),
            // 4. Inundación con datos faltantes (material y distancia al cauce ausentes) en La Luz
            new PropertyRiskInput(
                    "INM-0104",
                    "Suroriente",
                    "La Luz",
                    HazardType.INUNDACION,
                    "ALTA",
                    null,
                    null,
                    null,
                    "REGULAR",
                    false,
                    1, 1, 0, 5,
                    "B",
                    5,
                    1
            ),
            // 5. Deslizamiento crítico en El Bosque (pendiente pronunciada)
            new PropertyRiskInput(
                    "INM-0105",
                    "Suroccidente",
                    "El Bosque",
                    HazardType.DESLIZAMIENTO,
                    "ALTA",
                    null,
                    38.0,
                    "PRECARIO",
                    "MALO",
                    true,
                    2, 1, 1, 6,
                    "A",
                    8,
                    2
            ),
            // 6. Deslizamiento alto en Nueva Colombia
            new PropertyRiskInput(
                    "INM-0106",
                    "Suroccidente",
                    "Nueva Colombia",
                    HazardType.DESLIZAMIENTO,
                    "MEDIA",
                    null,
                    29.0,
                    "MIXTO",
                    "MALO",
                    false,
                    1, 1, 0, 4,
                    "B",
                    4,
                    2
            ),
            // 7. Deslizamiento con datos faltantes (estado estructural y SISBÉN ausentes) en Carlos Meisel
            new PropertyRiskInput(
                    "INM-0107",
                    "Suroccidente",
                    "Carlos Meisel",
                    HazardType.DESLIZAMIENTO,
                    "MEDIA",
                    null,
                    22.0,
                    "MIXTO",
                    null,
                    null,
                    0, 1, 0, 3,
                    null,
                    3,
                    1
            ),
            // 8. Incendio crítico/alto en La Pradera (no aplican distancia al cauce ni pendiente)
            new PropertyRiskInput(
                    "INM-0108",
                    "Suroccidente",
                    "La Pradera",
                    HazardType.INCENDIO,
                    "ALTA",
                    120.0,
                    10.0,
                    "PRECARIO",
                    "MALO",
                    true,
                    1, 1, 0, 4,
                    "A",
                    6,
                    2
            ),
            // 9. Incendio medio en Siape (datos completos, estructura sólida)
            new PropertyRiskInput(
                    "INM-0109",
                    "Riomar",
                    "Siape",
                    HazardType.INCENDIO,
                    "MEDIA",
                    80.0,
                    5.0,
                    "SOLIDO",
                    "BUENO",
                    false,
                    0, 1, 0, 4,
                    "C",
                    4,
                    0
            ),
            // 10. Inundación baja en Villas de San Pablo (vivienda sólida en buen estado, lejos de cauces)
            new PropertyRiskInput(
                    "INM-0110",
                    "Metropolitana",
                    "Villas de San Pablo",
                    HazardType.INUNDACION,
                    "BAJA",
                    290.0,
                    null,
                    "SOLIDO",
                    "BUENO",
                    false,
                    0, 0, 0, 3,
                    "D",
                    3,
                    0
            )
    );

    @Override
    public Optional<PropertyRiskInput> findById(String idInmueble) {
        if (idInmueble == null || idInmueble.isBlank()) {
            return Optional.empty();
        }
        String buscado = idInmueble.trim();
        return inmuebles.stream()
                .filter(inmueble -> inmueble.idInmueble().equalsIgnoreCase(buscado))
                .findFirst();
    }

    @Override
    public List<PropertyRiskInput> findAll(PropertyRiskQuery query) {
        if (query == null) {
            return inmuebles;
        }
        return inmuebles.stream().filter(query::coincide).toList();
    }
}
