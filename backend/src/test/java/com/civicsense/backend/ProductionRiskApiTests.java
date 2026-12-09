package com.civicsense.backend;

import com.civicsense.backend.domain.ports.RiskSnapshotProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "civicsense.api.cors.allowed-origins=https://mapa.example,https://portal.example")
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class ProductionRiskApiTests {
    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mvc;

    @Test
    void disablesMockProviderInProduction() throws Exception {
        assertThat(context.getBeansOfType(RiskSnapshotProvider.class)).isEmpty();
        mvc.perform(get("/api/inmuebles.geojson").accept("application/geo+json"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist("X-Data-Source"))
                .andExpect(jsonPath("$.error").value("datos_no_disponibles"));
    }

    @Test
    void acceptsConfiguredCorsOrigins() throws Exception {
        for (var origin : new String[]{"https://mapa.example", "https://portal.example"}) {
            mvc.perform(options("/api/indicadores")
                            .header(HttpHeaders.ORIGIN, origin)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
        }
    }
}
