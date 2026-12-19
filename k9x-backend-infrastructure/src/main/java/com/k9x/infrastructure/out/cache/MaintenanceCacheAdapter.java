package com.k9x.infrastructure.out.cache;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import com.k9x.application.utils.date.DateUtils;

import java.util.function.LongSupplier;

/**
 * Keeps the maintenance flag in memory for {@link #TTL_MILLIS}, because the maintenance filter asks for it on
 * every request. A write through this adapter replaces the cached value at once, so turning maintenance on or off
 * takes effect immediately on the machine that did it; another machine (if there ever is one) or a change made
 * straight in the database is seen within {@link #TTL_MILLIS}.
 */
public class MaintenanceCacheAdapter implements GetMaintenancePersistencePort, UpdateMaintenancePersistencePort {

    static final long TTL_MILLIS = 5_000;

    private record Cached(Long since, long readAt) {}

    private final GetMaintenancePersistencePort getDelegate;
    private final UpdateMaintenancePersistencePort updateDelegate;
    private final LongSupplier clock;
    private volatile Cached cached;

    public MaintenanceCacheAdapter(GetMaintenancePersistencePort getDelegate,
                                   UpdateMaintenancePersistencePort updateDelegate) {
        this(getDelegate, updateDelegate, DateUtils::nowUtcMillis);
    }

    MaintenanceCacheAdapter(GetMaintenancePersistencePort getDelegate,
                            UpdateMaintenancePersistencePort updateDelegate, LongSupplier clock) {
        this.getDelegate = getDelegate;
        this.updateDelegate = updateDelegate;
        this.clock = clock;
    }

    @Override
    public Long getMaintenanceSince() {
        Cached current = cached;
        long now = clock.getAsLong();
        if (current == null || now - current.readAt() >= TTL_MILLIS) {
            current = new Cached(getDelegate.getMaintenanceSince(), now);
            cached = current;
        }
        return current.since();
    }

    @Override
    public synchronized void updateMaintenance(UpdateMaintenancePersistencePayload payload) {
        updateDelegate.updateMaintenance(payload);
        cached = new Cached(payload.since(), clock.getAsLong());
    }
}
