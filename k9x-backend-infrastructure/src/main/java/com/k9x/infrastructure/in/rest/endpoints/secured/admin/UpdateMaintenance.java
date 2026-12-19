package com.k9x.infrastructure.in.rest.endpoints.secured.admin;

import com.k9x.application.maintenance.use_case.UpdateMaintenanceServiceCase;
import com.k9x.application.maintenance.use_case.command.UpdateMaintenanceCommand;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import com.k9x.infrastructure.in.rest.endpoints.maintenance.GetMaintenance;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * {@code PUT /secured/admin/maintenance} with {@code {"on": boolean}}: turns maintenance on or off and answers like
 * {@code GET /maintenance}, {@code {"on", "since"}}. Idempotent. Only the support account (403 otherwise); a body
 * without a boolean {@code on} is a 400.
 *
 * <p>Hand-written, like {@link RunCron}: an operator tool, deliberately not in the OAS definition.
 */
@RestController
public class UpdateMaintenance {

    private final UpdateMaintenanceServiceCase updateMaintenanceServiceCase;
    private final UserInfoDTO userDetails;

    public UpdateMaintenance(UpdateMaintenanceServiceCase updateMaintenanceServiceCase, UserInfoDTO userDetails) {
        this.updateMaintenanceServiceCase = updateMaintenanceServiceCase;
        this.userDetails = userDetails;
    }

    @PutMapping("/secured/admin/maintenance")
    public ResponseEntity<Map<String, Object>> updateMaintenance(@RequestBody Map<String, Object> body) {
        if (!(body.get("on") instanceof Boolean on)) {
            return ResponseEntity.badRequest().body(Map.of("error", "the body must be {\"on\": true|false}"));
        }
        return ResponseEntity.ok(GetMaintenance.body(
                updateMaintenanceServiceCase.updateMaintenance(new UpdateMaintenanceCommand(on), userDetails.getEmail())));
    }
}
