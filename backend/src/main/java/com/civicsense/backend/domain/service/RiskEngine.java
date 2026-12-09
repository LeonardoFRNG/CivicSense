package com.civicsense.backend.domain.service;

import com.civicsense.backend.domain.enums.RiskLevel;
import com.civicsense.backend.domain.model.RiskSnapshot.Contribution;
import com.civicsense.backend.domain.model.RiskSnapshot.Explanation;
import com.civicsense.backend.domain.model.RiskSnapshot.Factors;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

public final class RiskEngine {
    private final Weights weights;

    public RiskEngine(Weights weights) {
        this.weights = weights;
    }

    public Assessment assess(Factors factors) {
        if (factors == null) {
            throw new IllegalArgumentException("Risk factors are required");
        }
        var impacts = List.of(
                impact("amenaza", factors.hazard(), weights.hazard()),
                impact("vf", factors.physicalVulnerability(), weights.physicalVulnerability()),
                impact("vs", factors.socialVulnerability(), weights.socialVulnerability()),
                impact("exposicion", factors.exposure(), weights.exposure()));
        int score = impacts.stream().map(Impact::points)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(0, RoundingMode.HALF_UP).intValueExact();
        var contributions = impacts.stream()
                .sorted(Comparator.comparing(Impact::points).reversed())
                .map(impact -> new Contribution(impact.variable(), impact.points().doubleValue()))
                .toList();
        return new Assessment(score, classify(score), new Explanation(factors, contributions), contributions.getFirst());
    }

    private static Impact impact(String variable, Double factor, BigDecimal weight) {
        if (factor == null || !Double.isFinite(factor) || factor < 0 || factor > 100) {
            throw new IllegalArgumentException("Risk factor " + variable + " must be between 0 and 100");
        }
        return new Impact(variable, BigDecimal.valueOf(factor).multiply(weight));
    }

    private static RiskLevel classify(int score) {
        if (score >= 75) {
            return RiskLevel.CRITICO;
        }
        if (score >= 50) {
            return RiskLevel.ALTO;
        }
        if (score >= 25) {
            return RiskLevel.MEDIO;
        }
        return RiskLevel.BAJO;
    }

    private record Impact(String variable, BigDecimal points) {}

    public record Assessment(int score, RiskLevel level, Explanation explanation, Contribution dominantFactor) {}

    public record Weights(BigDecimal hazard, BigDecimal physicalVulnerability, BigDecimal socialVulnerability,
                          BigDecimal exposure) {
        public Weights {
            BigDecimal sum = BigDecimal.ZERO;
            for (BigDecimal weight : new BigDecimal[]{hazard, physicalVulnerability, socialVulnerability, exposure}) {
                if (weight == null || weight.signum() < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
                    throw new IllegalArgumentException("Each risk weight must be between 0 and 1");
                }
                sum = sum.add(weight);
            }
            if (sum.compareTo(BigDecimal.ONE) != 0) {
                throw new IllegalArgumentException("Risk weights must sum to 1");
            }
        }
    }
}
