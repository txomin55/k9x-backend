package com.k9x.infrastructure.out.postgres.maintenance;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import org.jooq.DSLContext;

import static com.k9x.infrastructure.out.postgres.jooq.generated.k9x.Tables.MAINTENANCE;

/**
 * Reads the single row of {@code k9x.maintenance}; no row at all means maintenance was never turned on: off.
 */
public class GetMaintenanceJooqAdapter implements GetMaintenancePersistencePort {

    private final DSLContext dsl;

    public GetMaintenanceJooqAdapter(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Long getMaintenanceSince() {
        return dsl.select(MAINTENANCE.SINCE)
                .from(MAINTENANCE)
                .where(MAINTENANCE.ID.eq(UpdateMaintenanceJooqAdapter.ROW))
                .fetchOne(MAINTENANCE.SINCE);
    }
}
