package com.civicsense.backend.risk.api.dto;

import com.civicsense.backend.risk.service.PagedRiskResult;

import java.util.List;

/**
 * DTO de respuesta paginada para la consulta priorizada de inmuebles en riesgo.
 */
public record PagedPrioritizedRiskResponse(
        List<PrioritizedPropertyResponse> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas
) {
    public static PagedPrioritizedRiskResponse fromResult(PagedRiskResult result, boolean incluirDetalleHogar) {
        List<PrioritizedPropertyResponse> items = result.contenido().stream()
                .map(item -> PrioritizedPropertyResponse.fromItem(item, incluirDetalleHogar))
                .toList();
        return new PagedPrioritizedRiskResponse(
                items,
                result.pagina(),
                result.tamano(),
                result.totalElementos(),
                result.totalPaginas()
        );
    }
}
