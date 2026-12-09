package com.civicsense.backend.infrastructure.controller;

import com.civicsense.backend.application.dto.ApiResponse;
import com.civicsense.backend.application.service.RiskQueryService;
import com.civicsense.backend.domain.model.RiskSnapshot;
import com.civicsense.backend.domain.ports.RiskSnapshotProvider;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RiskController {
    private static final String GEO_JSON = "application/geo+json";
    private static final MediaType GEO_JSON_TYPE = MediaType.parseMediaType(GEO_JSON);

    private final RiskQueryService queries;
    private final Optional<RiskSnapshotProvider> provider;

    public RiskController(RiskQueryService queries, Optional<RiskSnapshotProvider> provider) {
        this.queries = queries;
        this.provider = provider;
    }

    @GetMapping(value = "/inmuebles.geojson", produces = GEO_JSON)
    public ResponseEntity<?> properties() {
        return respond(GEO_JSON_TYPE, snapshot -> Optional.of(queries.properties(snapshot)));
    }

    @GetMapping(value = "/zonas.geojson", produces = GEO_JSON)
    public ResponseEntity<?> zones() {
        return respond(GEO_JSON_TYPE, snapshot -> Optional.of(queries.zones(snapshot)));
    }

    @GetMapping(value = "/inmuebles/{id}/explicacion", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> explanation(@PathVariable String id) {
        return respond(MediaType.APPLICATION_JSON, snapshot -> queries.explanation(snapshot, id));
    }

    @GetMapping(value = "/plan", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> plan() {
        return respond(MediaType.APPLICATION_JSON, snapshot -> Optional.of(queries.plan(snapshot)));
    }

    @GetMapping(value = "/indicadores", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> indicators() {
        return respond(MediaType.APPLICATION_JSON, snapshot -> Optional.of(queries.indicators(snapshot)));
    }

    private ResponseEntity<?> respond(MediaType mediaType, Function<RiskSnapshot, Optional<?>> query) {
        if (provider.isEmpty()) {
            return ResponseEntity.status(503).contentType(MediaType.APPLICATION_JSON)
                    .body(new ApiResponse.Error("datos_no_disponibles"));
        }
        var source = provider.get();
        var result = query.apply(source.snapshot());
        if (result.isEmpty()) {
            return ResponseEntity.status(404).header("X-Data-Source", source.dataSource())
                    .contentType(MediaType.APPLICATION_JSON).body(new ApiResponse.Error("inmueble_no_encontrado"));
        }
        return ResponseEntity.ok().header("X-Data-Source", source.dataSource())
                .contentType(mediaType).body(result.get());
    }
}
