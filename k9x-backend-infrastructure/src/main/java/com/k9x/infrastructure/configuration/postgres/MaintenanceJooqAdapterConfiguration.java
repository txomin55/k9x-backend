package com.k9x.infrastructure.configuration.postgres;

import com.k9x.infrastructure.out.cache.MaintenanceCacheAdapter;
import com.k9x.infrastructure.out.postgres.maintenance.GetMaintenanceJooqAdapter;
import com.k9x.infrastructure.out.postgres.maintenance.UpdateMaintenanceJooqAdapter;
import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One bean for both maintenance ports ({@code GetMaintenancePersistencePort} and
 * {@code UpdateMaintenancePersistencePort}): the cached adapter, so a write refreshes the value the reads get.
 */
@Configuration
public class MaintenanceJooqAdapterConfiguration {

    @Bean
    public MaintenanceCacheAdapter maintenancePersistencePort(DSLContext dsl) {
        return new MaintenanceCacheAdapter(new GetMaintenanceJooqAdapter(dsl), new UpdateMaintenanceJooqAdapter(dsl));
    }
}
