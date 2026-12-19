package com.k9x.infrastructure.out.cache;

import com.k9x.application.maintenance.port.GetMaintenancePersistencePort;
import com.k9x.application.maintenance.port.UpdateMaintenancePersistencePort;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class MaintenanceCacheAdapterTest {

    private final AtomicLong now = new AtomicLong(1_000_000);
    private final AtomicInteger reads = new AtomicInteger();
    private Long stored;
    private MaintenanceCacheAdapter adapter;

    @BeforeEach
    void setUp() {
        GetMaintenancePersistencePort get = () -> {
            reads.incrementAndGet();
            return stored;
        };
        UpdateMaintenancePersistencePort update = payload -> stored = payload.since();
        adapter = new MaintenanceCacheAdapter(get, update, now::get);
    }

    @Test
    void reads_the_database_once_per_ttl() {
        stored = 5L;

        assertThat(adapter.getMaintenanceSince()).isEqualTo(5L);
        assertThat(adapter.getMaintenanceSince()).isEqualTo(5L);
        assertThat(reads).hasValue(1);

        now.addAndGet(MaintenanceCacheAdapter.TTL_MILLIS);
        assertThat(adapter.getMaintenanceSince()).isEqualTo(5L);
        assertThat(reads).hasValue(2);
    }

    @Test
    void off_is_cached_too() {
        stored = null;

        assertThat(adapter.getMaintenanceSince()).isNull();
        assertThat(adapter.getMaintenanceSince()).isNull();
        assertThat(reads).hasValue(1);
    }

    @Test
    void a_write_on_this_machine_is_seen_at_once() {
        stored = null;
        assertThat(adapter.getMaintenanceSince()).isNull();

        adapter.updateMaintenance(new UpdateMaintenancePersistencePayload(7L));

        assertThat(adapter.getMaintenanceSince()).isEqualTo(7L);
        assertThat(stored).isEqualTo(7L);
        assertThat(reads).hasValue(1);

        adapter.updateMaintenance(new UpdateMaintenancePersistencePayload(null));
        assertThat(adapter.getMaintenanceSince()).isNull();
    }

    @Test
    void a_change_made_elsewhere_is_seen_once_the_ttl_is_over() {
        stored = null;
        assertThat(adapter.getMaintenanceSince()).isNull();

        stored = 9L;
        assertThat(adapter.getMaintenanceSince()).isNull();
        now.addAndGet(MaintenanceCacheAdapter.TTL_MILLIS);
        assertThat(adapter.getMaintenanceSince()).isEqualTo(9L);
    }
}
