package com.k9x.application.maintenance.use_case.dto;

/**
 * @param since when maintenance was turned on (epoch ms), {@code null} when it is off.
 */
public record MaintenanceDTO(boolean on, Long since) {

    public static MaintenanceDTO from(Long since) {
        return new MaintenanceDTO(since != null, since);
    }
}
