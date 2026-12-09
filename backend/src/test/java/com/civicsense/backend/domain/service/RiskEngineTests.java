package com.civicsense.backend.domain.service;

import com.civicsense.backend.domain.enums.RiskLevel;
import com.civicsense.backend.domain.model.RiskSnapshot.Contribution;
import com.civicsense.backend.domain.model.RiskSnapshot.Factors;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

class RiskEngineTests {
    private static final RiskEngine ENGINE = new RiskEngine(weights("0.40", "0.30", "0.20", "0.10"));

    @ParameterizedTest
    @CsvSource({"0,0,BAJO", "24,24,BAJO", "24.49,24,BAJO", "24.5,25,MEDIO", "25,25,MEDIO",
            "49,49,MEDIO", "49.5,50,ALTO", "50,50,ALTO", "74,74,ALTO", "74.5,75,CRITICO",
            "75,75,CRITICO", "100,100,CRITICO"})
    void roundsAndClassifies(double factor, int score, RiskLevel level) {
        var result = ENGINE.assess(new Factors(factor, factor, factor, factor));

        assertThat(result.score()).isEqualTo(score);
        assertThat(result.level()).isEqualTo(level);
    }

    @Test
    void explainsTheScoreAndOrdersContributionsByWeightedImpact() {
        var factors = new Factors(50.0, 90.0, 100.0, 20.0);
        var result = ENGINE.assess(factors);

        assertThat(result.explanation().factors()).isEqualTo(factors);
        assertThat(result.explanation().contributions()).containsExactly(
                new Contribution("vf", 27.0), new Contribution("amenaza", 20.0),
                new Contribution("vs", 20.0), new Contribution("exposicion", 2.0));
        assertThat(result.dominantFactor()).isEqualTo(new Contribution("vf", 27.0));
        assertThat((long) result.score()).isEqualTo(Math.round(result.explanation().contributions().stream()
                .mapToDouble(Contribution::impact).sum()));
    }

    @Test
    void breaksDominantFactorTiesInFactorOrder() {
        var result = ENGINE.assess(new Factors(25.0, 0.0, 50.0, 100.0));

        assertThat(result.dominantFactor()).isEqualTo(new Contribution("amenaza", 10.0));
        assertThat(result.explanation().contributions()).extracting(Contribution::variable)
                .containsExactly("amenaza", "vs", "exposicion", "vf");
    }

    @Test
    void contributionsKeepTheirFractionalPointsUntilScoreRounding() {
        var result = ENGINE.assess(new Factors(43.0, 51.0, 39.0, 22.0));
        var points = result.explanation().contributions().stream().mapToDouble(Contribution::impact).sum();

        assertThat(points).isCloseTo(42.5, within(1e-10));
        assertThat(result.score()).isEqualTo(43);
    }

    @Test
    void rejectsMissingFactors() {
        assertThatIllegalArgumentException().isThrownBy(() -> ENGINE.assess(null));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(doubles = {-0.01, 100.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidValuesInEveryFactor(Double invalid) {
        for (var factors : new Factors[]{new Factors(invalid, 50.0, 50.0, 50.0),
                new Factors(50.0, invalid, 50.0, 50.0), new Factors(50.0, 50.0, invalid, 50.0),
                new Factors(50.0, 50.0, 50.0, invalid)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> ENGINE.assess(factors));
        }
    }

    @ParameterizedTest
    @CsvSource({"-0.1,0.4,0.4,0.3", "1.1,0,0,0", "0.4,0.3,0.2,0.11", "0.4,0.3,0.2,0.09999999999"})
    void rejectsOutOfRangeWeightsOrInvalidSum(String hazard, String physical, String social, String exposure) {
        assertThatIllegalArgumentException().isThrownBy(() -> weights(hazard, physical, social, exposure));
    }

    @Test
    void rejectsMissingWeightAndAcceptsZeroWeight() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new RiskEngine.Weights(null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE));

        var exposureOnly = new RiskEngine(weights("0", "0", "0", "1"));
        assertThat(exposureOnly.assess(new Factors(100.0, 80.0, 50.0, 25.0)).score()).isEqualTo(25);
    }

    private static RiskEngine.Weights weights(String hazard, String physical, String social, String exposure) {
        return new RiskEngine.Weights(new BigDecimal(hazard), new BigDecimal(physical),
                new BigDecimal(social), new BigDecimal(exposure));
    }
}
