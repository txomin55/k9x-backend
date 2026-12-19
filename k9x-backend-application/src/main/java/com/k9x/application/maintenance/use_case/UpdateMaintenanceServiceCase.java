package com.k9x.application.maintenance.use_case;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import com.k9x.application.maintenance.use_case.command.UpdateMaintenanceCommand;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import com.k9x.application.utils.auth.AuthAssertions;

/**
 * Turns maintenance on or off. Only the support account may: it turns it on before a production load and off
 * once it has checked what was loaded. Idempotent: turning on what is on keeps when it was turned on.
 */
public class UpdateMaintenanceServiceCase {

    private final GetMaintenancePersistencePort getMaintenancePersistencePort;
    private final UpdateMaintenancePersistencePort updateMaintenancePersistencePort;

    public UpdateMaintenanceServiceCase(GetMaintenancePersistencePort getMaintenancePersistencePort,
                                        UpdateMaintenancePersistencePort updateMaintenancePersistencePort) {
        this.getMaintenancePersistencePort = getMaintenancePersistencePort;
        this.updateMaintenancePersistencePort = updateMaintenancePersistencePort;
    }

    public MaintenanceDTO updateMaintenance(UpdateMaintenanceCommand command, String email) {
        AuthAssertions.assertSupport(email);
        Long currentSince = getMaintenancePersistencePort.getMaintenanceSince();
        UpdateMaintenancePersistencePayload payload = UpdateMaintenancePersistencePayload.from(command, currentSince);
        updateMaintenancePersistencePort.updateMaintenance(payload);
        return MaintenanceDTO.from(payload.since());
    }
}
