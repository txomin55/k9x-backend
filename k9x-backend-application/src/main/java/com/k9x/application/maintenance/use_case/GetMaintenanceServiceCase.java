package com.k9x.application.maintenance.use_case;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.use_case.dto.MaintenanceDTO;
import com.k9x.application.utils.auth.AuthAssertions;

/**
 * Whether the app is in maintenance, for anybody (the frontend shows its maintenance screen with it), and whether
 * a request has to be turned away because of it: while it is on, everybody but the support account is, so the
 * support account can check a production load before anybody else sees it.
 */
public class GetMaintenanceServiceCase {

    private final GetMaintenancePersistencePort getMaintenancePersistencePort;

    public GetMaintenanceServiceCase(GetMaintenancePersistencePort getMaintenancePersistencePort) {
        this.getMaintenancePersistencePort = getMaintenancePersistencePort;
    }

    public MaintenanceDTO getMaintenance() {
        return MaintenanceDTO.from(getMaintenancePersistencePort.getMaintenanceSince());
    }

    /**
     * @param email the authenticated user's email, {@code null} for an anonymous request.
     */
    public boolean blocks(String email) {
        return getMaintenancePersistencePort.getMaintenanceSince() != null && !AuthAssertions.isSupport(email);
    }
}
