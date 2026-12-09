package com.civicsense.backend.risk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propiedades de integración con el servidor local de IA QVAC (API compatible con OpenAI).
 */
@ConfigurationProperties(prefix = "civicsense.qvac")
public record QvacProperties(
        boolean enabled,
        String baseUrl,
        String chatCompletionsPath,
        String model,
        int timeoutMs,
        String apiKey
) {
    private static final int TIMEOUT_DEFECTO_MS = 3000;
    private static final String RUTA_DEFECTO_CHAT = "/v1/chat/completions";

    public QvacProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8085";
        }
        if (chatCompletionsPath == null || chatCompletionsPath.isBlank()) {
            chatCompletionsPath = RUTA_DEFECTO_CHAT;
        }
        if (model == null || model.isBlank()) {
            model = "qvac-local";
        }
        if (timeoutMs <= 0) {
            timeoutMs = TIMEOUT_DEFECTO_MS;
        }
    }
}
