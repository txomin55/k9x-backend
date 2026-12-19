package com.k9x.application.maintenance.port.payload;

import com.k9x.application.maintenance.use_case.command.UpdateMaintenanceCommand;
import com.k9x.application.utils.date.DateUtils;

/**
 * @param since when maintenance was turned on (epoch ms); {@code null} turns it off.
 */
public record UpdateMaintenancePersistencePayload(Long since) {

    /**
     * Idempotent: turning on what is already on keeps the original {@code since}.
     */
    public static UpdateMaintenancePersistencePayload from(UpdateMaintenanceCommand command, Long currentSince) {
        if (!command.on()) {
            return new UpdateMaintenancePersistencePayload(null);
        }
        return new UpdateMaintenancePersistencePayload(currentSince != null ? currentSince : DateUtils.nowUtcMillis());
    }
}
