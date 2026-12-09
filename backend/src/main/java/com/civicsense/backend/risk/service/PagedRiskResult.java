package com.civicsense.backend.risk.service;

import java.util.List;

/**
 * Resultado paginado de inmuebles priorizados por puntaje de riesgo descendente.
 */
public record PagedRiskResult(
        List<PrioritizedRiskItem> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas
) {
}
