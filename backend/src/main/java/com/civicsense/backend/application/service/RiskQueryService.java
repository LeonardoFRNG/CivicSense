package com.civicsense.backend.application.service;

import com.civicsense.backend.application.dto.ApiResponse;
import com.civicsense.backend.domain.model.RiskSnapshot;
import com.civicsense.backend.domain.model.RiskSnapshot.Coordinates;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

import static com.civicsense.backend.domain.enums.RiskLevel.*;

@Service
public class RiskQueryService {
    public ApiResponse.FeatureCollection<ApiResponse.Property> properties(RiskSnapshot snapshot) {
        return new ApiResponse.FeatureCollection<>(snapshot.properties().stream().map(property -> {
            var population = property.population();
            var properties = new ApiResponse.Property(property.id(), property.zoneId(), property.neighborhood(),
                    property.hazardType(), property.score(), contractValue(property.level()), property.rank(),
                    population.people(), population.childrenUnderFive(), population.olderAdults(),
                    population.peopleWithDisabilities(), property.newConstruction());
            return new ApiResponse.Feature<>(new ApiResponse.Geometry("Point", position(property.coordinates())),
                    properties);
        }).toList());
    }

    public ApiResponse.FeatureCollection<ApiResponse.Zone> zones(RiskSnapshot snapshot) {
        return new ApiResponse.FeatureCollection<>(snapshot.zones().stream().flatMap(zone -> {
            var properties = new ApiResponse.Zone(zone.id(), zone.hazardType(), zone.rainfallThreshold());
            var ring = zone.boundary().stream().map(RiskQueryService::position).toList();
            var line = zone.watercourse().stream().map(RiskQueryService::position).toList();
            return Stream.of(new ApiResponse.Feature<>(new ApiResponse.Geometry("Polygon", List.of(ring)), properties),
                    new ApiResponse.Feature<>(new ApiResponse.Geometry("LineString", line), properties));
        }).toList());
    }

    public Optional<ApiResponse.Explanation> explanation(RiskSnapshot snapshot, String id) {
        return Optional.ofNullable(snapshot.explanations().get(id)).map(explanation -> {
            var factors = explanation.factors();
            return new ApiResponse.Explanation(new ApiResponse.Factors(factors.hazard(),
                    factors.physicalVulnerability(), factors.socialVulnerability(), factors.exposure()),
                    explanation.contributions().stream()
                            .map(item -> new ApiResponse.Contribution(item.variable(), item.impact())).toList());
        });
    }

    public List<ApiResponse.Intervention> plan(RiskSnapshot snapshot) {
        return snapshot.interventions().stream()
                .map(item -> new ApiResponse.Intervention(item.zoneId(), contractValue(item.measure()), item.order(),
                        item.rule(), item.properties(), item.people(), item.criticalBefore(), item.criticalAfter(),
                        item.peopleBefore(), item.peopleAfter()))
                .toList();
    }

    public ApiResponse.Indicators indicators(RiskSnapshot snapshot) {
        var properties = snapshot.properties();
        var counts = new int[com.civicsense.backend.domain.enums.RiskLevel.values().length];
        int totalPeople = 0;
        int criticalPeople = 0;
        int childrenUnderFive = 0;
        int olderAdults = 0;
        int peopleWithDisabilities = 0;
        for (var property : properties) {
            var population = property.population();
            counts[property.level().ordinal()]++;
            totalPeople += population.people();
            if (property.level() == CRITICO) {
                criticalPeople += population.people();
                childrenUnderFive += population.childrenUnderFive();
                olderAdults += population.olderAdults();
                peopleWithDisabilities += population.peopleWithDisabilities();
            }
        }
        return new ApiResponse.Indicators(properties.size(), totalPeople,
                new ApiResponse.LevelCounts(counts[CRITICO.ordinal()], counts[ALTO.ordinal()],
                        counts[MEDIO.ordinal()], counts[BAJO.ordinal()]),
                new ApiResponse.Population(criticalPeople, childrenUnderFive, olderAdults, peopleWithDisabilities));
    }

    private static List<Double> position(Coordinates coordinates) {
        return List.of(coordinates.longitude(), coordinates.latitude());
    }

    private static String contractValue(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
