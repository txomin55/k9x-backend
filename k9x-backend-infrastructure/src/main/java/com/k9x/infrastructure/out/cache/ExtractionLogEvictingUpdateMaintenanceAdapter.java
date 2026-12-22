package com.k9x.infrastructure.out.cache;

import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;

/**
 * Empties the extraction log's cache when maintenance is turned off, which is how a production load ends: the
 * trials it brought are listed at once instead of when the cache expires.
 */
public class ExtractionLogEvictingUpdateMaintenanceAdapter implements UpdateMaintenancePersistencePort {

    private final UpdateMaintenancePersistencePort delegate;
    private final ExtractionLogCacheAdapter extractionLogCache;

    public ExtractionLogEvictingUpdateMaintenanceAdapter(UpdateMaintenancePersistencePort delegate,
                                                         ExtractionLogCacheAdapter extractionLogCache) {
        this.delegate = delegate;
        this.extractionLogCache = extractionLogCache;
    }

    @Override
    public void updateMaintenance(UpdateMaintenancePersistencePayload payload) {
        delegate.updateMaintenance(payload);
        if (payload.since() == null) {
            extractionLogCache.evict();
        }
    }
}
