package com.civicsense.backend.risk.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SampleRiskApiTest {
    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void usaElSampleEnRankingYConservaLosIdsDeZona() throws Exception {
        mvc.perform(get("/api/v1/inmuebles/riesgo").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elementos").value(910))
                .andExpect(jsonPath("$.contenido[0].posicion").value(1))
                .andExpect(jsonPath("$.contenido[0].id_zona").isString())
                .andExpect(jsonPath("$.contenido[0].construccion_nueva").isBoolean());
        mvc.perform(get("/api/v1/inmuebles/riesgo").param("zona", "zi-01").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elementos").value(95))
                .andExpect(jsonPath("$.contenido[0].id_zona").value("ZI-01"));
    }

    @Test
    void agrupaPorIdZonaYElResumenCoincideConLaLineaBaseYElPlan() throws Exception {
        var cuerpo = mvc.perform(get("/api/v1/plan")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var plan = mapper.readTree(cuerpo);
        assertThat(plan.isArray()).isTrue();
        assertThat(plan.size()).isEqualTo(14);
        var zonas = new HashSet<String>();
        int criticosAntes = 0;
        int criticosDespues = 0;
        int personasAntes = 0;
        int personasDespues = 0;
        for (var zona : plan) {
            zonas.add(zona.get("id_zona").asString());
            assertThat(zona.get("orden").asInt()).isEqualTo(zonas.size());
            assertThat(zona.get("barrios_cubiertos").isEmpty()).isFalse();
            assertThat(zona.get("medidas").isEmpty()).isFalse();
            assertThat(zona.has("id_hogar")).isFalse();
            assertThat(zona.get("criticos_despues").asInt()).isLessThanOrEqualTo(zona.get("criticos_antes").asInt());
            assertThat(zona.get("personas_despues").asInt()).isLessThanOrEqualTo(zona.get("personas_antes").asInt());
            criticosAntes += zona.get("criticos_antes").asInt();
            criticosDespues += zona.get("criticos_despues").asInt();
            personasAntes += zona.get("personas_antes").asInt();
            personasDespues += zona.get("personas_despues").asInt();
        }
        assertThat(zonas).hasSize(14).contains("ZI-02", "ZI-03", "ZD-02", "ZD-03", "ZF-01", "ZF-02");
        mvc.perform(get("/api/v1/plan/resumen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zonas").value(14))
                .andExpect(jsonPath("$.criticos_antes").value(criticosAntes))
                .andExpect(jsonPath("$.criticos_despues").value(criticosDespues))
                .andExpect(jsonPath("$.personas_antes").value(personasAntes))
                .andExpect(jsonPath("$.personas_despues").value(personasDespues))
                .andExpect(jsonPath("$.reduccion_criticos").value(criticosAntes - criticosDespues));
        mvc.perform(get("/api/v1/inmuebles/riesgo").param("nivel", "CRITICO").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total_elementos").value(criticosAntes));
        mvc.perform(get("/api/v1/plan").param("zona", "zi-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id_zona").value("ZI-03"));
        var repeticion = mvc.perform(get("/api/v1/plan")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(repeticion).isEqualTo(cuerpo);
    }
}
