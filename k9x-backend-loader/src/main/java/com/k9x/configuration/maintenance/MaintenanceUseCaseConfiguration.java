package com.k9x.configuration.maintenance;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.use_case.GetMaintenanceServiceCase;
import com.k9x.application.maintenance.use_case.UpdateMaintenanceServiceCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MaintenanceUseCaseConfiguration {

    @Bean
    public GetMaintenanceServiceCase getMaintenanceServiceCase(
            GetMaintenancePersistencePort getMaintenancePersistencePort) {
        return new GetMaintenanceServiceCase(getMaintenancePersistencePort);
    }

    @Bean
    public UpdateMaintenanceServiceCase updateMaintenanceServiceCase(
            GetMaintenancePersistencePort getMaintenancePersistencePort,
            UpdateMaintenancePersistencePort updateMaintenancePersistencePort) {
        return new UpdateMaintenanceServiceCase(getMaintenancePersistencePort, updateMaintenancePersistencePort);
    }
}
