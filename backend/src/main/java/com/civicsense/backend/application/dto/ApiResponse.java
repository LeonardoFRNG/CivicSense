package com.civicsense.backend.application.dto;

import java.util.List;

public final class ApiResponse {
    private ApiResponse() {}

    public record FeatureCollection<P>(String type, List<Feature<P>> features) {
        public FeatureCollection(List<Feature<P>> features) {
            this("FeatureCollection", features);
        }
    }

    public record Feature<P>(String type, Geometry geometry, P properties) {
        public Feature(Geometry geometry, P properties) {
            this("Feature", geometry, properties);
        }
    }

    public record Geometry(String type, List<?> coordinates) {}

    public record Property(String idInmueble, String idZona, String barrio, String tipoAmenaza,
                           int score, String nivel, int rank, int personas, int menores5,
                           int mayores, int discapacidad, boolean construccionNueva) {}

    public record Zone(String idZona, String tipoAmenaza, double umbralLluvia) {}

    public record Explanation(Factors factores, List<Contribution> contribuciones) {}

    public record Factors(double amenaza, double vf, double vs, double exposicion) {}

    public record Contribution(String variable, double aporte) {}

    public record Intervention(String idZona, String medida, int orden, String regla,
                               int inmuebles, int personas, int criticosAntes, int criticosDespues,
                               int personasAntes, int personasDespues) {}

    public record Indicators(int totalInmuebles, int totalPersonas, LevelCounts porNivel,
                             Population poblacionCritica) {}

    public record LevelCounts(int critico, int alto, int medio, int bajo) {}

    public record Population(int personas, int menores5, int mayores, int discapacidad) {}

    public record Error(String error) {}
}
