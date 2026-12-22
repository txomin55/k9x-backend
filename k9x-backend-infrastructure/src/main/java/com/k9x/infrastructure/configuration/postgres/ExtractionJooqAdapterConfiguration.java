package com.k9x.infrastructure.configuration.postgres;

import com.k9x.infrastructure.out.cache.ExtractionLogCacheAdapter;
import com.k9x.infrastructure.out.postgres.extractions.GetExtractedCompetitionsJooqAdapter;
import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ExtractionJooqAdapterConfiguration {

    private final DSLContext dsl;

    ExtractionJooqAdapterConfiguration(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Declared as the cache and not as its port, so the maintenance adapter can empty it. */
    @Bean
    public ExtractionLogCacheAdapter getExtractedCompetitionsPersistencePort() {
        return new ExtractionLogCacheAdapter(new GetExtractedCompetitionsJooqAdapter(dsl));
    }
}
