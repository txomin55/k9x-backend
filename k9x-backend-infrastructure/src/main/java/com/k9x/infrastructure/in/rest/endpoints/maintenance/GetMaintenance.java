package com.k9x.infrastructure.in.rest.endpoints.maintenance;

import com.k9x.application.maintenance.use_case.GetMaintenanceServiceCase;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Public {@code GET /maintenance}: {@code {"on": boolean, "since": epoch ms or null}}. No token needed, and the
 * maintenance filter lets it through, so the frontend can tell its users why everything else answers 503.
 *
 * <p>Hand-written: the maintenance endpoints are an operator tool, deliberately not in the OAS definition.
 */
@RestController
public class GetMaintenance {

    private final GetMaintenanceServiceCase getMaintenanceServiceCase;

    public GetMaintenance(GetMaintenanceServiceCase getMaintenanceServiceCase) {
        this.getMaintenanceServiceCase = getMaintenanceServiceCase;
    }

    @GetMapping("/maintenance")
    public ResponseEntity<Map<String, Object>> getMaintenance() {
        return ResponseEntity.ok(body(getMaintenanceServiceCase.getMaintenance()));
    }

    /**
     * A {@code LinkedHashMap}, not {@code Map.of}: {@code since} goes out as {@code null} when it is off.
     */
    public static Map<String, Object> body(MaintenanceDTO maintenance) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("on", maintenance.on());
        body.put("since", maintenance.since());
        return body;
    }
}
