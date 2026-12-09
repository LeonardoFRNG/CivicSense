package com.civicsense.backend.infrastructure.mock;

import com.civicsense.backend.domain.enums.InterventionMeasure;
import com.civicsense.backend.domain.model.RiskSnapshot;
import com.civicsense.backend.domain.ports.RiskSnapshotProvider;
import com.civicsense.backend.domain.service.RiskEngine;
import com.civicsense.backend.domain.service.RiskEngine.Assessment;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static com.civicsense.backend.domain.enums.InterventionMeasure.*;
import static com.civicsense.backend.domain.enums.RiskLevel.CRITICO;
import static com.civicsense.backend.domain.model.RiskSnapshot.*;

@Component
@Profile("!prod & !production")
public class MockRiskSnapshotProvider implements RiskSnapshotProvider {
    private final RiskSnapshot snapshot;

    public MockRiskSnapshotProvider(RiskEngine engine) {
        var inputs = List.of(
                new PropertyInput("I-001", "Z-01", "Barrio Simulado Norte", "inundacion",
                        new Population(5, 1, 1, 1), false, new Coordinates(-74.082, 4.649),
                        new Factors(95.0, 87.0, 90.0, 96.0)),
                new PropertyInput("I-002", "Z-01", "Barrio Simulado Norte", "inundacion",
                        new Population(3, 0, 1, 0), true, new Coordinates(-74.080, 4.648),
                        new Factors(72.0, 74.0, 67.0, 77.0)),
                new PropertyInput("I-004", "Z-02", "Barrio Simulado Sur", "avenida_torrencial",
                        new Population(2, 0, 0, 0), true, new Coordinates(-74.089, 4.639),
                        new Factors(25.0, 19.0, 17.0, 22.0)),
                new PropertyInput("I-003", "Z-02", "Barrio Simulado Sur", "avenida_torrencial",
                        new Population(4, 1, 0, 0), false, new Coordinates(-74.091, 4.640),
                        new Factors(43.0, 51.0, 39.0, 22.0)));
        var assessed = inputs.stream()
                .map(input -> new AssessedProperty(input, engine.assess(input.factors())))
                .sorted(Comparator.comparingInt((AssessedProperty item) -> item.assessment().score()).reversed()
                        .thenComparing(item -> item.input().id()))
                .toList();

        var properties = new ArrayList<Property>();
        var explanations = new HashMap<String, Explanation>();
        for (var item : assessed) {
            var input = item.input();
            var result = item.assessment();
            properties.add(new Property(input.id(), input.zoneId(), input.neighborhood(), input.hazardType(),
                    result.score(), result.level(), properties.size() + 1, input.population(),
                    input.newConstruction(), input.coordinates()));
            explanations.put(input.id(), result.explanation());
        }

        var zones = List.of(
                    new Zone("Z-01", "inundacion", 40,
                            rectangle(-74.084, 4.646, -74.078, 4.651),
                            List.of(new Coordinates(-74.083, 4.651), new Coordinates(-74.079, 4.646))),
                    new Zone("Z-02", "avenida_torrencial", 55,
                            rectangle(-74.094, 4.637, -74.087, 4.643),
                            List.of(new Coordinates(-74.093, 4.643), new Coordinates(-74.088, 4.637))));
        var north = assessed.stream().filter(item -> item.input().zoneId().equals("Z-01")).toList();
        var south = assessed.stream().filter(item -> item.input().zoneId().equals("Z-02")).toList();
        var relocation = north.stream().filter(item -> item.input().id().equals("I-001")).toList();
        var mitigated = north.stream()
                .map(item -> item.input().id().equals("I-001")
                        ? new AssessedProperty(item.input(), engine.assess(new Factors(55.0, 60.0, 90.0, 50.0)))
                        : item)
                .toList();
        var interventions = List.of(
                intervention("Z-01", MITIGAR, 1, "Escenario simulado de mitigacion", north, mitigated),
                intervention("Z-01", REUBICAR, 2, "Escenario simulado de reubicacion", relocation, List.of()),
                intervention("Z-02", VIGILAR, 3, "Escenario simulado de vigilancia", south, south),
                intervention("Z-02", COMUNICAR, 4, "Escenario simulado de comunicacion", south, south));
        snapshot = new RiskSnapshot(List.copyOf(properties), zones, Map.copyOf(explanations), interventions);
    }

    private static Intervention intervention(String zoneId, InterventionMeasure measure, int order, String rule,
                                             List<AssessedProperty> before, List<AssessedProperty> after) {
        var criticalBefore = before.stream().filter(item -> item.assessment().level() == CRITICO).toList();
        var criticalAfter = after.stream().filter(item -> item.assessment().level() == CRITICO).toList();
        return new Intervention(zoneId, measure, order, rule, before.size(), people(before),
                criticalBefore.size(), criticalAfter.size(), people(criticalBefore), people(criticalAfter));
    }

    private static int people(List<AssessedProperty> properties) {
        return properties.stream().mapToInt(item -> item.input().population().people()).sum();
    }

    @Override
    public RiskSnapshot snapshot() {
        return snapshot;
    }

    @Override
    public String dataSource() {
        return "mock";
    }

    private static List<Coordinates> rectangle(double west, double south, double east, double north) {
        Coordinates start = new Coordinates(west, south);
        return List.of(start, new Coordinates(east, south), new Coordinates(east, north),
                new Coordinates(west, north), start);
    }

    private record PropertyInput(String id, String zoneId, String neighborhood, String hazardType,
                                 Population population, boolean newConstruction, Coordinates coordinates,
                                 Factors factors) {}

    private record AssessedProperty(PropertyInput input, Assessment assessment) {}
}
