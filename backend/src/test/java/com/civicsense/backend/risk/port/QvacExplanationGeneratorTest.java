package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.config.QvacProperties;
import com.civicsense.backend.risk.domain.FactorContribution;
import com.civicsense.backend.risk.domain.FactorGroup;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class QvacExplanationGeneratorTest {

    private final List<FactorContribution> topTresFactores = List.of(
            new FactorContribution("NIVEL_AMENAZA", "Nivel de amenaza", FactorGroup.AMENAZA,
                    "ALTA", 1.0, 0.30, 30.0, false),
            new FactorContribution("POBLACION_VULNERABLE", "Población vulnerable", FactorGroup.VULNERABILIDAD_SOCIAL,
                    "3 de 5 personas", 0.60, 0.15, 9.0, false),
            new FactorContribution("DIST_CAUCE", "Distancia al cauce", FactorGroup.AMENAZA,
                    "35 m", 0.88, 0.10, 8.8, false)
    );

    @Test
    void usaPlantillaCuandoQvacEstaDeshabilitado() {
        QvacProperties props = new QvacProperties(false, "http://localhost:8085", "/v1/chat/completions", "qvac-local", 1500, "");
        QvacExplanationGenerator generator = new QvacExplanationGenerator(props);

        ExplanationResult result = generator.generate(RiskLevel.CRITICO, HazardType.INUNDACION, topTresFactores);

        assertEquals(ExplanationOrigin.PLANTILLA, result.origen());
        assertFalse(result.texto().isBlank());
    }

    @Test
    void retornaTextoDeQvacYNoEnviaDatosDeHogaresCuandoServidorResponde() {
        QvacProperties props = new QvacProperties(true, "http://localhost:8085", "/v1/chat/completions", "qvac-local", 1500, "");
        RestClient.Builder builder = RestClient.builder().baseUrl(props.baseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        String respuestaOpenAi = """
                {
                  "choices": [
                    {
                      "message": {
                        "role": "assistant",
                        "content": "Tu vivienda presenta un nivel de riesgo crítico ante inundaciones principalmente por el nivel de amenaza de la zona y la cercanía al cauce. Es importante vigilar los desbordamientos y seguir las alertas comunitarias."
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo("http://localhost:8085/v1/chat/completions"))
                .andExpect(content().string(containsString("CRITICO")))
                .andExpect(content().string(containsString("Distancia al cauce")))
                .andExpect(content().string(not(containsString("INM-0123"))))
                .andRespond(withSuccess(respuestaOpenAi, MediaType.APPLICATION_JSON));

        QvacExplanationGenerator generator = new QvacExplanationGenerator(props, builder.build());
        ExplanationResult result = generator.generate(RiskLevel.CRITICO, HazardType.INUNDACION, topTresFactores);

        server.verify();
        assertEquals(ExplanationOrigin.QVAC, result.origen());
        assertEquals(
                "Tu vivienda presenta un nivel de riesgo crítico ante inundaciones principalmente por el nivel de amenaza de la zona y la cercanía al cauce. Es importante vigilar los desbordamientos y seguir las alertas comunitarias.",
                result.texto()
        );
    }

    @Test
    void caeAPlantillaCuandoQvacFallaOEstaNoDisponible() {
        QvacProperties props = new QvacProperties(true, "http://localhost:8085", "/v1/chat/completions", "qvac-local", 1500, "");
        RestClient.Builder builder = RestClient.builder().baseUrl(props.baseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("http://localhost:8085/v1/chat/completions"))
                .andRespond(withServerError());

        QvacExplanationGenerator generator = new QvacExplanationGenerator(props, builder.build());
        ExplanationResult result = generator.generate(RiskLevel.CRITICO, HazardType.INUNDACION, topTresFactores);

        server.verify();
        assertEquals(ExplanationOrigin.PLANTILLA, result.origen());
        assertFalse(result.texto().isBlank());
    }
}
