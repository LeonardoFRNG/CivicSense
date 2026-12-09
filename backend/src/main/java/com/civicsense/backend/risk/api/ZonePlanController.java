package com.civicsense.backend.risk.api;

import com.civicsense.backend.risk.service.ZonePlanService;
import com.civicsense.backend.risk.service.ZonePlanService.PlanSummary;
import com.civicsense.backend.risk.service.ZonePlanService.ZoneIntervention;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ZonePlanController {
    private final ZonePlanService planService;

    public ZonePlanController(ZonePlanService planService) {
        this.planService = planService;
    }

    @GetMapping("/api/v1/plan")
    public List<ZoneIntervention> generarPlan(@RequestParam(required = false) String zona) {
        return planService.generate(zona);
    }

    @GetMapping("/api/v1/plan/resumen")
    public PlanSummary resumirPlan(@RequestParam(required = false) String zona) {
        return planService.summarize(zona);
    }
}
