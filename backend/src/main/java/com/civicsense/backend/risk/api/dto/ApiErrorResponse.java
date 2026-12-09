package com.civicsense.backend.risk.api.dto;

import java.time.Instant;

/**
 * Estructura estándar para respuestas de error en la API REST.
 */
public record ApiErrorResponse(
        String codigo,
        String mensaje,
        Instant timestamp
) {
    public static ApiErrorResponse of(String codigo, String mensaje) {
        return new ApiErrorResponse(codigo, mensaje, Instant.now());
    }
}
