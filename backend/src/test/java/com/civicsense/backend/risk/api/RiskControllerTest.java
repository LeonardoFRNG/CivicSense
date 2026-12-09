package com.civicsense.backend.risk.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("risk-fixtures")
class RiskControllerTest {

    private static final Set<String> FACTORES_HOGAR = Set.of(
            "POBLACION_VULNERABLE", "GRUPO_SISBEN", "PERSONAS_EXPUESTAS"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void obtieneRiesgoDeInmuebleExistenteConEstructuraEsperadaYOcultandoDatosDeHogar() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/api/v1/inmuebles/INM-0123/riesgo")
                        .header("Origin", "http://localhost:4200"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(jsonPath("$.id_inmueble", is("INM-0123")))
                .andExpect(jsonPath("$.puntaje", is(91.58)))
                .andExpect(jsonPath("$.nivel", is("CRITICO")))
                .andExpect(jsonPath("$.version_pesos", is("v1.0")))
                .andExpect(jsonPath("$.tipo_amenaza", is("INUNDACION")))
                .andExpect(jsonPath("$.factores", hasSize(10)))
                .andExpect(jsonPath("$.factores[0].valor_normalizado", is(1.0)))
                .andExpect(jsonPath("$.factores[0].dato_faltante", is(false)))
                .andExpect(jsonPath("$.idInmueble").doesNotExist())
                .andReturn();

        JsonNode root = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
        JsonNode factores = root.get("factores");
        for (int i = 0; i < factores.size(); i++) {
            JsonNode factor = factores.get(i);
            String codigo = factor.get("codigo").asString();
            if (FACTORES_HOGAR.contains(codigo)) {
                assertEquals("Reservado (uso interno)", factor.get("valor_original").asString(),
                        "No debe exponer valor original de hogar en " + codigo);
            }
            if (i < factores.size() - 1) {
                double actual = factor.get("contribucion").asDouble();
                double siguiente = factores.get(i + 1).get("contribucion").asDouble();
                assertTrue(actual >= siguiente, "Los factores deben venir ordenados por contribución descendente");
            }
        }
    }

    @Test
    void devuelveExplicacionConPlantillaCuandoQvacEstaDeshabilitadoSinAlterarPuntaje() throws Exception {
        MvcResult baseResult = mockMvc.perform(get("/api/v1/inmuebles/INM-0123/riesgo"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode baseJson = objectMapper.readTree(baseResult.getResponse().getContentAsString());

        MvcResult expResult = mockMvc.perform(get("/api/v1/inmuebles/INM-0123/riesgo/explicacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id_inmueble", is("INM-0123")))
                .andExpect(jsonPath("$.nivel", is("CRITICO")))
                .andExpect(jsonPath("$.origen_explicacion", is("PLANTILLA")))
                .andExpect(jsonPath("$.explicacion", is(notNullValue())))
                .andReturn();

        JsonNode expJson = objectMapper.readTree(expResult.getResponse().getContentAsString());
        assertEquals(baseJson.get("puntaje").asDouble(), expJson.get("puntaje").asDouble(), 0.001);
        assertEquals(baseJson.get("factores"), expJson.get("factores"));
        assertFalse(expJson.get("explicacion").asString().isBlank());
    }

    @Test
    void devuelve404ConEstructuraConsistenteCuandoInmuebleNoExiste() throws Exception {
        mockMvc.perform(get("/api/v1/inmuebles/INM-NO-EXISTE/riesgo"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo", is("INMUEBLE_NO_ENCONTRADO")))
                .andExpect(jsonPath("$.mensaje", is(notNullValue())))
                .andExpect(jsonPath("$.timestamp", is(notNullValue())));
    }

    @Test
    void listaInmueblesPriorizadosEnOrdenDescendenteConPosicionCorrecta() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/api/v1/inmuebles/riesgo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina", is(0)))
                .andExpect(jsonPath("$.tamano", is(20)))
                .andExpect(jsonPath("$.total_elementos", is(10)))
                .andExpect(jsonPath("$.contenido", hasSize(10)))
                .andReturn();

        JsonNode root = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
        JsonNode contenido = root.get("contenido");
        for (int i = 0; i < contenido.size(); i++) {
            assertEquals(i + 1, contenido.get(i).get("posicion").asInt(), "Posición incorrecta en índice " + i);
            if (i < contenido.size() - 1) {
                double actual = contenido.get(i).get("puntaje").asDouble();
                double siguiente = contenido.get(i + 1).get("puntaje").asDouble();
                assertTrue(actual >= siguiente, "La lista debe venir ordenada por puntaje descendente");
            }
        }
    }

    @Test
    void paginacionConservaPosicionGlobalYFiltraCorrectamente() throws Exception {
        mockMvc.perform(get("/api/v1/inmuebles/riesgo")
                        .param("page", "1")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina", is(1)))
                .andExpect(jsonPath("$.tamano", is(3)))
                .andExpect(jsonPath("$.total_elementos", is(10)))
                .andExpect(jsonPath("$.total_paginas", is(4)))
                .andExpect(jsonPath("$.contenido", hasSize(3)))
                .andExpect(jsonPath("$.contenido[0].posicion", is(4)))
                .andExpect(jsonPath("$.contenido[1].posicion", is(5)))
                .andExpect(jsonPath("$.contenido[2].posicion", is(6)));

        mockMvc.perform(get("/api/v1/inmuebles/riesgo")
                        .param("zona", "Suroriente")
                        .param("barrio", "Rebolo")
                        .param("amenaza", "INUNDACION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elementos", is(1)))
                .andExpect(jsonPath("$.contenido[0].id_inmueble", is("INM-0103")))
                .andExpect(jsonPath("$.contenido[0].posicion", is(1)));

        mockMvc.perform(get("/api/v1/inmuebles/riesgo")
                        .param("nivel", "CRITICO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elementos", greaterThan(0)))
                .andExpect(jsonPath("$.contenido[0].nivel", is("CRITICO")));
    }

    @Test
    void devuelvePaginaVaciaCuandoElDesplazamientoSuperaUnEntero() throws Exception {
        mockMvc.perform(get("/api/v1/inmuebles/riesgo")
                        .param("page", "2147483647")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elementos", is(10)))
                .andExpect(jsonPath("$.contenido", hasSize(0)));
    }

    @Test
    void generaUnaIntervencionPorZonaConCoberturaYOrden() throws Exception {
        mockMvc.perform(get("/api/v1/plan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].zona", is("Suroccidente")))
                .andExpect(jsonPath("$[0].medida", is("REUBICAR")))
                .andExpect(jsonPath("$[0].nivel", is("CRITICO")))
                .andExpect(jsonPath("$[0].orden", is(1)))
                .andExpect(jsonPath("$[0].regla", is(notNullValue())))
                .andExpect(jsonPath("$[0].cobertura.inmuebles", is(2)))
                .andExpect(jsonPath("$[0].cobertura.personas", is(10)))
                .andExpect(jsonPath("$[0].cobertura.vulnerables", is(6)))
                .andExpect(jsonPath("$[1].zona", is("Riomar")));

        mockMvc.perform(get("/api/v1/plan").param("zona", "riomar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].zona", is("Riomar")))
                .andExpect(jsonPath("$[0].orden", is(1)))
                .andExpect(jsonPath("$[0].cobertura.vulnerables", is(3)));

        mockMvc.perform(get("/api/v1/plan").param("zona", "desconocida"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void devuelve400CuandoParametroEnumEsInvalido() throws Exception {
        mockMvc.perform(get("/api/v1/inmuebles/riesgo")
                        .param("nivel", "INVALIDO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo", is("PARAMETRO_INVALIDO")))
                .andExpect(jsonPath("$.mensaje", is(notNullValue())))
                .andExpect(jsonPath("$.timestamp", is(notNullValue())));
    }
}
