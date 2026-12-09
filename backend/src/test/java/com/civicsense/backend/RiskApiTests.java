package com.civicsense.backend;

import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RiskApiTests {
    private static final String GEO_JSON = "application/geo+json";
    private static final String FRONTEND = "http://localhost:4200";

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsPropertiesAsGeoJsonWithLongitudeFirstAndValidLevels() throws Exception {
        assertExample("/api/inmuebles.geojson", GEO_JSON, "inmuebles.geojson")
                .andExpect(jsonPath("$.features[0].geometry.coordinates[0]").value(-74.082))
                .andExpect(jsonPath("$.features[0].geometry.coordinates[1]").value(4.649));

        List<Map<String, Object>> properties = properties();
        assertThat(properties).extracting(item -> item.get("nivel"))
                .containsExactlyInAnyOrder("critico", "alto", "medio", "bajo");
        assertThat(properties).allSatisfy(item -> assertThat((Integer) item.get("score")).isBetween(0, 100));
    }

    @Test
    void returnsZonePolygonsAndWatercoursesReferencedByProperties() throws Exception {
        var response = assertExample("/api/zonas.geojson", GEO_JSON, "zonas.geojson")
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> zones = JsonPath.read(response, "$.features[*].properties");
        var zoneHazards = zones.stream()
                .map(zone -> List.of(zone.get("id_zona"), zone.get("tipo_amenaza"))).toList();
        assertThat(properties()).allSatisfy(property -> assertThat(zoneHazards)
                .contains(List.of(property.get("id_zona"), property.get("tipo_amenaza"))));
    }

    @Test
    void returnsExplanationForEachProperty() throws Exception {
        assertExample("/api/inmuebles/I-001/explicacion", MediaType.APPLICATION_JSON_VALUE, "explicacion.json");

        for (var property : properties()) {
            mvc.perform(get("/api/inmuebles/{id}/explicacion", property.get("id_inmueble")))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(header().string("X-Data-Source", "mock"))
                    .andExpect(jsonPath("$.factores.amenaza").isNumber())
                    .andExpect(jsonPath("$.factores.vf").isNumber())
                    .andExpect(jsonPath("$.factores.vs").isNumber())
                    .andExpect(jsonPath("$.factores.exposicion").isNumber())
                    .andExpect(jsonPath("$.contribuciones[0].variable").isString())
                    .andExpect(jsonPath("$.contribuciones[0].aporte").isNumber());
        }
    }

    @Test
    void returnsNotFoundForUnknownProperty() throws Exception {
        mvc.perform(get("/api/inmuebles/desconocido/explicacion"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().string("X-Data-Source", "mock"))
                .andExpect(content().json("""
                        {"error":"inmueble_no_encontrado"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void returnsInterventionPlan() throws Exception {
        assertExample("/api/plan", MediaType.APPLICATION_JSON_VALUE, "plan.json");
    }

    @Test
    void returnsIndicatorsConsistentWithProperties() throws Exception {
        var properties = properties();
        var critical = properties.stream().filter(item -> "critico".equals(item.get("nivel"))).toList();
        var response = assertExample("/api/indicadores", MediaType.APPLICATION_JSON_VALUE, "indicadores.json")
                .andExpect(jsonPath("$.total_inmuebles").value(properties.size()))
                .andExpect(jsonPath("$.total_personas").value(sum(properties, "personas")));

        for (var level : List.of("critico", "alto", "medio", "bajo")) {
            int count = (int) properties.stream().filter(item -> level.equals(item.get("nivel"))).count();
            response.andExpect(jsonPath("$.por_nivel." + level).value(count));
        }
        for (var field : List.of("personas", "menores5", "mayores", "discapacidad")) {
            response.andExpect(jsonPath("$.poblacion_critica." + field).value(sum(critical, field)));
        }
    }

    @Test
    void allowsAngularOriginAndExposesDataSourceHeader() throws Exception {
        mvc.perform(get("/api/indicadores").header(HttpHeaders.ORIGIN, FRONTEND))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "X-Data-Source"));

        mvc.perform(options("/api/inmuebles.geojson")
                        .header(HttpHeaders.ORIGIN, FRONTEND)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET"));
    }

    @Test
    void rejectsUnconfiguredOrigin() throws Exception {
        mvc.perform(get("/api/indicadores").header(HttpHeaders.ORIGIN, "https://unconfigured.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private ResultActions assertExample(String endpoint, String mediaType, String filename) throws Exception {
        var example = Files.readString(Path.of("docs", "api", "examples", filename));
        return mvc.perform(get(endpoint).accept(mediaType))
                .andExpect(status().isOk())
                .andExpect(content().contentType(mediaType))
                .andExpect(header().string("X-Data-Source", "mock"))
                .andExpect(content().json(example, JsonCompareMode.STRICT));
    }

    private List<Map<String, Object>> properties() throws Exception {
        var response = mvc.perform(get("/api/inmuebles.geojson")).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.features[*].properties");
    }

    private static int sum(List<Map<String, Object>> properties, String field) {
        return properties.stream().mapToInt(item -> (Integer) item.get(field)).sum();
    }
}
