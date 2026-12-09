package com.civicsense.backend.risk.port;

import com.civicsense.backend.risk.config.QvacProperties;
import com.civicsense.backend.risk.domain.FactorContribution;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Implementación de {@link ExplanationGenerator} que consulta el servidor local QVAC de Tether
 * mediante su API HTTP compatible con OpenAI.
 *
 * <p>Privacidad y determinismo: únicamente envía el nivel de riesgo, el tipo de amenaza y los
 * 3 factores de mayor contribución (nunca datos personales ni de hogares). Si QVAC está deshabilitado,
 * no responde o excede el timeout configurado, retorna una explicación fija de plantilla con
 * {@link ExplanationOrigin#PLANTILLA}.</p>
 */
@Component
public class QvacExplanationGenerator implements ExplanationGenerator {

    private static final Logger log = LoggerFactory.getLogger(QvacExplanationGenerator.class);
    private static final double TEMPERATURA_BAJA = 0.2;
    private static final int MAX_TOKENS_RESPUESTA = 180;

    private final QvacProperties properties;
    private final RestClient restClient;

    @Autowired
    public QvacExplanationGenerator(QvacProperties properties) {
        this(properties, construirRestClient(properties));
    }

    /**
     * Constructor auxiliar para pruebas unitarias con {@link RestClient} mockeado.
     */
    QvacExplanationGenerator(QvacProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public ExplanationResult generate(
            RiskLevel nivel,
            HazardType tipoAmenaza,
            List<FactorContribution> topFactores
    ) {
        if (!properties.enabled()) {
            return new ExplanationResult(construirPlantilla(nivel, tipoAmenaza, topFactores), ExplanationOrigin.PLANTILLA);
        }

        try {
            String promptUsuario = construirPrompt(nivel, tipoAmenaza, topFactores);
            ChatCompletionRequest request = new ChatCompletionRequest(
                    properties.model(),
                    List.of(
                            new ChatMessage("system",
                                    "Eres un asistente de CivicSense en Barranquilla. Redacta exactamente 2 o 3 frases claras, "
                                            + "empáticas y en español sencillo para un ciudadano explicando el nivel de riesgo "
                                            + "y los factores principales. No inventes cifras ni menciones datos personales."),
                            new ChatMessage("user", promptUsuario)
                    ),
                    TEMPERATURA_BAJA,
                    MAX_TOKENS_RESPUESTA
            );

            // NOTA: Confirmar en la documentación oficial de QVAC (servidor local compatible con OpenAI)
            // si el endpoint de chat completions corresponde exactamente a '/v1/chat/completions' o requiere
            // un prefijo distinto; puede ajustarse mediante la propiedad 'civicsense.qvac.chat-completions-path'.
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(properties.chatCompletionsPath())
                    .contentType(MediaType.APPLICATION_JSON);

            if (properties.apiKey() != null && !properties.apiKey().isBlank()) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey().trim());
            }

            ChatCompletionResponse response = spec.body(request)
                    .retrieve()
                    .body(ChatCompletionResponse.class);

            if (response != null && response.choices() != null && !response.choices().isEmpty()) {
                ChatMessage message = response.choices().get(0).message();
                if (message != null && message.content() != null && !message.content().isBlank()) {
                    return new ExplanationResult(message.content().trim(), ExplanationOrigin.QVAC);
                }
            }
            log.warn("QVAC devolvió una respuesta vacía; se usará plantilla de respaldo.");
        } catch (Exception ex) {
            log.warn("No fue posible obtener explicación desde QVAC ({}); se usará plantilla de respaldo.", ex.getMessage());
        }

        return new ExplanationResult(construirPlantilla(nivel, tipoAmenaza, topFactores), ExplanationOrigin.PLANTILLA);
    }

    private static RestClient construirRestClient(QvacProperties properties) {
        Duration timeout = Duration.ofMillis(properties.timeoutMs());
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    private static String construirPrompt(
            RiskLevel nivel,
            HazardType tipoAmenaza,
            List<FactorContribution> topFactores
    ) {
        String resumenFactores = topFactores.stream()
                .map(f -> String.format(Locale.US, "- %s (%s): aporte %.2f puntos",
                        f.nombre(), f.grupo().name(), f.contribucion()))
                .collect(Collectors.joining("\n"));

        return "Nivel de riesgo calculado: " + nivel.name()
                + "\nAmenaza principal: " + descripcionAmenaza(tipoAmenaza)
                + "\nFactores con mayor contribución:\n" + resumenFactores
                + "\nExplica al ciudadano en 2 o 3 frases simples por qué tiene este nivel de riesgo y qué aspectos vigilar.";
    }

    private static String construirPlantilla(
            RiskLevel nivel,
            HazardType tipoAmenaza,
            List<FactorContribution> topFactores
    ) {
        String amenazaTexto = descripcionAmenaza(tipoAmenaza);
        String factoresTexto = topFactores.isEmpty()
                ? "las condiciones generales del entorno"
                : topFactores.stream()
                        .map(f -> f.nombre().toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(", "));

        String recomendacion = switch (nivel) {
            case CRITICO -> "Se recomienda atención prioritaria, seguimiento con las autoridades locales de gestión del riesgo y revisión preventiva inmediata.";
            case ALTO -> "Se aconseja tomar medidas preventivas a corto plazo y mantenerse atento a las alertas comunitarias del sector.";
            case MEDIO -> "Es conveniente realizar mejoras preventivas graduales y participar en las jornadas de monitoreo del barrio.";
            case BAJO -> "Las condiciones actuales muestran menor exposición, aunque se sugiere mantener las medidas básicas de prevención.";
        };

        return String.format(
                "Este inmueble presenta un nivel de riesgo %s frente a amenaza de %s. "
                        + "Los factores que más influyen en este resultado son: %s. %s",
                nivel.name(), amenazaTexto, factoresTexto, recomendacion
        );
    }

    private static String descripcionAmenaza(HazardType tipoAmenaza) {
        return switch (tipoAmenaza) {
            case INUNDACION -> "inundación";
            case DESLIZAMIENTO -> "deslizamiento";
            case INCENDIO -> "incendio";
        };
    }

    private record ChatCompletionRequest(
            String model,
            List<ChatMessage> messages,
            double temperature,
            int max_tokens
    ) {
    }

    private record ChatMessage(
            String role,
            String content
    ) {
    }

    private record ChatCompletionResponse(
            List<Choice> choices
    ) {
    }

    private record Choice(
            ChatMessage message
    ) {
    }
}
