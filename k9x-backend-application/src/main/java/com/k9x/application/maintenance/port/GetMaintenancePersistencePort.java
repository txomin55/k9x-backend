package com.k9x.application.maintenance.port;

public interface GetMaintenancePersistencePort {

    /**
     * @return when maintenance was turned on (epoch ms), or {@code null} when it is off.
     */
    Long getMaintenanceSince();
}
