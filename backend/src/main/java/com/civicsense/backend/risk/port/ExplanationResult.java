package com.civicsense.backend.risk.port;

/**
 * Texto de explicación ciudadana junto con su origen ({@code QVAC} o {@code PLANTILLA}).
 */
public record ExplanationResult(
        String texto,
        ExplanationOrigin origen
) {
}
