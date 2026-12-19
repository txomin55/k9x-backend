package com.k9x.infrastructure.configuration.memory;

import com.k9x.infrastructure.out.memory.crons.CronRunsInMemoryAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One bean for the three cron-run ports (create, update, get): a single in-memory store, see
 * {@link CronRunsInMemoryAdapter} for why that is enough.
 */
@Configuration
public class CronRunsAdapterConfiguration {

    @Bean
    public CronRunsInMemoryAdapter cronRunPersistencePort() {
        return new CronRunsInMemoryAdapter();
    }
}
