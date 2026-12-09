package com.civicsense.backend.risk.api;

import com.civicsense.backend.risk.api.dto.PagedPrioritizedRiskResponse;
import com.civicsense.backend.risk.api.dto.RiskExplanationResponse;
import com.civicsense.backend.risk.api.dto.RiskResultResponse;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.service.PagedRiskResult;
import com.civicsense.backend.risk.service.RiskExplanationResult;
import com.civicsense.backend.risk.service.RiskService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST para la consulta del riesgo territorial explicable por inmueble.
 * No contiene lógica de negocio ni consultas SQL; delega en {@link RiskService}.
 */
@RestController("propertyRiskController")
@RequestMapping("/api/v1/inmuebles")
@Validated
public class RiskController {

    private static final String PAGINA_DEFECTO = "0";
    private static final String TAMANO_DEFECTO = "20";
    private static final int TAMANO_MAXIMO_PAGINA = 100;

    // TODO: Cuando se implemente autenticación y autorización (Spring Security), habilitar el detalle
    // de valores originales provenientes de hogares únicamente para roles ADMINISTRADOR y FUNCIONARIO_CAMPO,
    // y restringir al rol CIUDADANO a vistas agregadas por zona (sin detalle por inmueble ni hogar).
    private static final boolean INCLUIR_DETALLE_HOGAR_SIN_AUTH = false;

    private final RiskService riskService;

    public RiskController(RiskService riskService) {
        this.riskService = riskService;
    }

    /**
     * Calcula y expone el riesgo explicable de un inmueble específico.
     */
    @GetMapping("/{id}/riesgo")
    public ResponseEntity<RiskResultResponse> obtenerRiesgoPorInmueble(
            @PathVariable("id") @NotBlank(message = "El id del inmueble es obligatorio") String id
    ) {
        RiskResult result = riskService.calculateForProperty(id);
        return ResponseEntity.ok(RiskResultResponse.fromDomain(result, INCLUIR_DETALLE_HOGAR_SIN_AUTH));
    }

    /**
     * Calcula el riesgo determinista del inmueble y agrega una explicación en lenguaje ciudadano
     * generada mediante QVAC (o plantilla de respaldo si no está disponible).
     */
    @GetMapping("/{id}/riesgo/explicacion")
    public ResponseEntity<RiskExplanationResponse> obtenerExplicacionRiesgoPorInmueble(
            @PathVariable("id") @NotBlank(message = "El id del inmueble es obligatorio") String id
    ) {
        RiskExplanationResult result = riskService.explainForProperty(id);
        return ResponseEntity.ok(RiskExplanationResponse.fromResult(result, INCLUIR_DETALLE_HOGAR_SIN_AUTH));
    }

    /**
     * Lista inmuebles priorizados de mayor a menor puntaje de riesgo, con filtros opcionales y paginación.
     */
    @GetMapping("/riesgo")
    public ResponseEntity<PagedPrioritizedRiskResponse> listarInmueblesPriorizados(
            @RequestParam(required = false) String zona,
            @RequestParam(required = false) String barrio,
            @RequestParam(required = false) RiskLevel nivel,
            @RequestParam(required = false) HazardType amenaza,
            @RequestParam(defaultValue = PAGINA_DEFECTO) @Min(0) int page,
            @RequestParam(defaultValue = TAMANO_DEFECTO) @Min(1) @Max(TAMANO_MAXIMO_PAGINA) int size
    ) {
        PagedRiskResult result = riskService.listPrioritized(zona, barrio, nivel, amenaza, page, size);
        return ResponseEntity.ok(PagedPrioritizedRiskResponse.fromResult(result, INCLUIR_DETALLE_HOGAR_SIN_AUTH));
    }
}
