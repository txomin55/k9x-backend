package com.k9x.infrastructure.out.postgres.maintenance;

import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import org.jooq.DSLContext;

import static com.k9x.infrastructure.out.postgres.jooq.generated.k9x.Tables.MAINTENANCE;

/**
 * Upserts the single row of {@code k9x.maintenance}, so the table needs no seed row.
 */
public class UpdateMaintenanceJooqAdapter implements UpdateMaintenancePersistencePort {

    static final int ROW = 1;

    private final DSLContext dsl;

    public UpdateMaintenanceJooqAdapter(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void updateMaintenance(UpdateMaintenancePersistencePayload payload) {
        dsl.insertInto(MAINTENANCE)
                .set(MAINTENANCE.ID, ROW)
                .set(MAINTENANCE.SINCE, payload.since())
                .onConflict(MAINTENANCE.ID)
                .doUpdate()
                .set(MAINTENANCE.SINCE, payload.since())
                .execute();
    }
}
