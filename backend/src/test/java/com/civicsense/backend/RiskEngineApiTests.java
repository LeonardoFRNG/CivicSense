package com.civicsense.backend;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "civicsense.risk.weights.hazard=0",
        "civicsense.risk.weights.physical-vulnerability=0",
        "civicsense.risk.weights.social-vulnerability=0",
        "civicsense.risk.weights.exposure=1"
})
@AutoConfigureMockMvc
class RiskEngineApiTests {
    @Autowired
    private MockMvc mvc;

    @Test
    void configuredWeightsPropagateThroughPropertiesExplanationsIndicatorsAndPlan() throws Exception {
        List<Map<String, Object>> properties = JsonPath.read(response("/api/inmuebles.geojson"),
                "$.features[*].properties");
        assertThat(properties).extracting(item -> item.get("id_inmueble"))
                .containsExactly("I-001", "I-002", "I-003", "I-004");
        assertThat(properties).extracting(item -> item.get("rank")).containsExactly(1, 2, 3, 4);
        assertThat(properties).extracting(item -> item.get("score")).containsExactly(96, 77, 22, 22);
        assertThat(properties).extracting(item -> item.get("nivel")).containsExactly("critico", "critico", "bajo", "bajo");
        for (var property : properties) {
            var explanation = response("/api/inmuebles/" + property.get("id_inmueble") + "/explicacion");
            List<Number> impacts = JsonPath.read(explanation, "$.contribuciones[*].aporte");
            int score = impacts.stream().map(value -> new BigDecimal(value.toString()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(0, RoundingMode.HALF_UP).intValueExact();
            assertThat(property.get("score")).isEqualTo(score);
            assertThat(JsonPath.<String>read(explanation, "$.contribuciones[0].variable")).isEqualTo("exposicion");
        }

        var critical = properties.stream().filter(item -> "critico".equals(item.get("nivel"))).toList();
        var indicators = response("/api/indicadores");
        assertThat(JsonPath.<Integer>read(indicators, "$.por_nivel.critico")).isEqualTo(critical.size());
        assertThat(JsonPath.<Integer>read(indicators, "$.poblacion_critica.personas"))
                .isEqualTo(critical.stream().mapToInt(item -> (Integer) item.get("personas")).sum());

        List<Map<String, Object>> plan = JsonPath.read(response("/api/plan"), "$");
        assertThat(plan).anySatisfy(item -> {
            assertThat(item).containsEntry("medida", "mitigar")
                    .containsEntry("criticos_antes", 2).containsEntry("personas_antes", 8)
                    .containsEntry("criticos_despues", 1).containsEntry("personas_despues", 3);
        }).anySatisfy(item -> {
            assertThat(item).containsEntry("medida", "reubicar")
                    .containsEntry("criticos_antes", 1).containsEntry("personas_antes", 5)
                    .containsEntry("criticos_despues", 0).containsEntry("personas_despues", 0);
        });
    }

    private String response(String path) throws Exception {
        return mvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().string("X-Data-Source", "mock"))
                .andReturn().getResponse().getContentAsString();
    }
}
