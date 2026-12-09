package com.civicsense.backend.infrastructure.mock;

import com.civicsense.backend.domain.model.RiskSnapshot;
import com.civicsense.backend.domain.ports.RiskSnapshotProvider;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import static com.civicsense.backend.domain.enums.InterventionMeasure.*;
import static com.civicsense.backend.domain.enums.RiskLevel.*;
import static com.civicsense.backend.domain.model.RiskSnapshot.*;

@Component
@Profile("!prod & !production")
public class MockRiskSnapshotProvider implements RiskSnapshotProvider {
    private final RiskSnapshot snapshot = new RiskSnapshot(
            List.of(
                    new Property("I-001", "Z-01", "Barrio Simulado Norte", "inundacion", 92, CRITICO, 1,
                            new Population(5, 1, 1, 1), false, new Coordinates(-74.082, 4.649)),
                    new Property("I-002", "Z-01", "Barrio Simulado Norte", "inundacion", 75, ALTO, 2,
                            new Population(3, 0, 1, 0), true, new Coordinates(-74.080, 4.648)),
                    new Property("I-003", "Z-02", "Barrio Simulado Sur", "avenida_torrencial", 54, MEDIO, 3,
                            new Population(4, 1, 0, 0), false, new Coordinates(-74.091, 4.640)),
                    new Property("I-004", "Z-02", "Barrio Simulado Sur", "avenida_torrencial", 21, BAJO, 4,
                            new Population(2, 0, 0, 0), true, new Coordinates(-74.089, 4.639))),
            List.of(
                    new Zone("Z-01", "inundacion", 40,
                            rectangle(-74.084, 4.646, -74.078, 4.651),
                            List.of(new Coordinates(-74.083, 4.651), new Coordinates(-74.079, 4.646))),
                    new Zone("Z-02", "avenida_torrencial", 55,
                            rectangle(-74.094, 4.637, -74.087, 4.643),
                            List.of(new Coordinates(-74.093, 4.643), new Coordinates(-74.088, 4.637)))),
            Map.of(
                    "I-001", explanation(0.95, 0.87, 0.90, 0.96, 0.42, 0.25, 0.15, 0.10),
                    "I-002", explanation(0.82, 0.74, 0.67, 0.77, 0.33, 0.22, 0.12, 0.08),
                    "I-003", explanation(0.63, 0.51, 0.49, 0.54, 0.24, 0.15, 0.10, 0.05),
                    "I-004", explanation(0.25, 0.19, 0.17, 0.22, 0.10, 0.05, 0.04, 0.02)),
            List.of(
                    new Intervention("Z-01", MITIGAR, 1, "Escenario simulado de mitigacion", 2, 8, 1, 0, 5, 0),
                    new Intervention("Z-01", REUBICAR, 2, "Escenario simulado de reubicacion", 1, 5, 1, 0, 5, 0),
                    new Intervention("Z-02", VIGILAR, 3, "Escenario simulado de vigilancia", 2, 6, 0, 0, 0, 0),
                    new Intervention("Z-02", COMUNICAR, 4, "Escenario simulado de comunicacion", 2, 6, 0, 0, 0, 0)));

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

    private static Explanation explanation(double hazard, double physical, double social, double exposure,
                                           double hazardImpact, double physicalImpact, double socialImpact,
                                           double exposureImpact) {
        return new Explanation(new Factors(hazard, physical, social, exposure), List.of(
                new Contribution("amenaza", hazardImpact), new Contribution("vf", physicalImpact),
                new Contribution("vs", socialImpact), new Contribution("exposicion", exposureImpact)));
    }
}
