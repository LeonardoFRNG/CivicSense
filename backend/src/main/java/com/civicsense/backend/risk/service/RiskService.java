package com.civicsense.backend.risk.service;

import com.civicsense.backend.risk.domain.FactorContribution;
import com.civicsense.backend.risk.domain.HazardType;
import com.civicsense.backend.risk.domain.PropertyNotFoundException;
import com.civicsense.backend.risk.domain.PropertyRiskInput;
import com.civicsense.backend.risk.domain.RiskCalculator;
import com.civicsense.backend.risk.domain.RiskLevel;
import com.civicsense.backend.risk.domain.RiskResult;
import com.civicsense.backend.risk.port.ExplanationGenerator;
import com.civicsense.backend.risk.port.ExplanationResult;
import com.civicsense.backend.risk.port.PropertyRiskInputProvider;
import com.civicsense.backend.risk.port.PropertyRiskQuery;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Servicio de aplicación que coordina la obtención de datos de inmuebles, el cálculo
 * determinista del riesgo territorial y la generación opcional de explicaciones ciudadanas.
 */
@Service
public class RiskService {

    private static final int MAX_FACTORES_EXPLICACION = 3;

    private final PropertyRiskInputProvider inputProvider;
    private final RiskCalculator riskCalculator;
    private final ExplanationGenerator explanationGenerator;

    public RiskService(
            PropertyRiskInputProvider inputProvider,
            RiskCalculator riskCalculator,
            ExplanationGenerator explanationGenerator
    ) {
        this.inputProvider = Objects.requireNonNull(inputProvider, "El proveedor de inmuebles es obligatorio");
        this.riskCalculator = Objects.requireNonNull(riskCalculator, "El calculador de riesgo es obligatorio");
        this.explanationGenerator = Objects.requireNonNull(explanationGenerator, "El generador de explicaciones es obligatorio");
    }

    /**
     * Obtiene y calcula el riesgo explicable de un inmueble específico.
     */
    public RiskResult calculateForProperty(String idInmueble) {
        PropertyRiskInput input = inputProvider.findById(idInmueble)
                .orElseThrow(() -> new PropertyNotFoundException(idInmueble));
        return riskCalculator.calculate(input);
    }

    /**
     * Calcula el riesgo determinista del inmueble y genera una explicación en lenguaje simple
     * usando únicamente el nivel, tipo de amenaza y los 3 factores con mayor contribución.
     */
    public RiskExplanationResult explainForProperty(String idInmueble) {
        RiskResult riesgo = calculateForProperty(idInmueble);
        List<FactorContribution> topTresFactores = riesgo.factores().stream()
                .limit(MAX_FACTORES_EXPLICACION)
                .toList();
        ExplanationResult explicacion = explanationGenerator.generate(
                riesgo.nivel(),
                riesgo.tipoAmenaza(),
                topTresFactores
        );
        return new RiskExplanationResult(riesgo, explicacion);
    }

    /**
     * Lista inmuebles priorizados por puntaje descendente, con filtros opcionales y paginación.
     * La posición (1 = mayor riesgo) se asigna sobre el conjunto filtrado completo antes de paginar.
     */
    public PagedRiskResult listPrioritized(
            String zona,
            String barrio,
            RiskLevel nivel,
            HazardType amenaza,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("El parámetro 'page' debe ser mayor o igual a 0");
        }
        if (size < 1) {
            throw new IllegalArgumentException("El parámetro 'size' debe ser mayor o igual a 1");
        }

        List<PropertyRiskInput> candidatos = inputProvider.findAll(new PropertyRiskQuery(zona, barrio, amenaza));

        List<RiskResult> calculadosYOrdenados = candidatos.stream()
                .map(riskCalculator::calculate)
                .filter(resultado -> nivel == null || resultado.nivel() == nivel)
                .sorted(Comparator.comparingDouble(RiskResult::puntaje).reversed()
                        .thenComparing(RiskResult::idInmueble))
                .toList();

        long totalElementos = calculadosYOrdenados.size();
        int totalPaginas = totalElementos == 0 ? 0 : (int) Math.ceil((double) totalElementos / size);

        int inicio = (int) Math.min((long) page * size, totalElementos);
        int fin = (int) Math.min((long) inicio + size, totalElementos);

        List<PrioritizedRiskItem> paginaContenido = new ArrayList<>(fin - inicio);
        for (int i = inicio; i < fin; i++) {
            paginaContenido.add(new PrioritizedRiskItem(i + 1, calculadosYOrdenados.get(i)));
        }

        return new PagedRiskResult(paginaContenido, page, size, totalElementos, totalPaginas);
    }
}
