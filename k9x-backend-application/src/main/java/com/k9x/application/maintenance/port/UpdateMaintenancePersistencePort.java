package com.k9x.application.maintenance.port;

import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;

public interface UpdateMaintenancePersistencePort {
    void updateMaintenance(UpdateMaintenancePersistencePayload payload);
}
