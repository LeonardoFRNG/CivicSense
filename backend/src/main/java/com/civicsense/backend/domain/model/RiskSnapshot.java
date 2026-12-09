package com.civicsense.backend.domain.model;

import com.civicsense.backend.domain.enums.InterventionMeasure;
import com.civicsense.backend.domain.enums.RiskLevel;
import java.util.List;
import java.util.Map;

public record RiskSnapshot(
        List<Property> properties,
        List<Zone> zones,
        Map<String, Explanation> explanations,
        List<Intervention> interventions
) {
    public record Coordinates(double longitude, double latitude) {}

    public record Population(int people, int childrenUnderFive, int olderAdults, int peopleWithDisabilities) {}

    public record Property(String id, String zoneId, String neighborhood, String hazardType, int score,
                           RiskLevel level, int rank, Population population, boolean newConstruction,
                           Coordinates coordinates) {}

    public record Zone(String id, String hazardType, double rainfallThreshold,
                       List<Coordinates> boundary, List<Coordinates> watercourse) {}

    public record Factors(Double hazard, Double physicalVulnerability, Double socialVulnerability,
                          Double exposure) {}

    public record Contribution(String variable, double impact) {}

    public record Explanation(Factors factors, List<Contribution> contributions) {}

    public record Intervention(String zoneId, InterventionMeasure measure, int order, String rule,
                               int properties, int people, int criticalBefore, int criticalAfter,
                               int peopleBefore, int peopleAfter) {}
}
