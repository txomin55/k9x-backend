package com.k9x.infrastructure.out.cache;

import com.k9x.application.extractions.use_case.dto.FetchExtractionLogStageDTO;
import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class ExtractionLogCacheAdapterTest {

    private final AtomicLong now = new AtomicLong(1_000_000);
    private final AtomicInteger reads = new AtomicInteger();
    private List<FetchExtractionLogStageDTO> stored = List.of(stage("s1"));
    private ExtractionLogCacheAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new ExtractionLogCacheAdapter(() -> {
            reads.incrementAndGet();
            return stored;
        }, now::get);
    }

    @Test
    void reads_the_database_once_per_ttl() {
        assertThat(adapter.getExtractedStages()).containsExactly(stage("s1"));
        stored = List.of(stage("s1"), stage("s2"));

        now.addAndGet(ExtractionLogCacheAdapter.TTL_MILLIS - 1);
        assertThat(adapter.getExtractedStages()).containsExactly(stage("s1"));
        assertThat(reads).hasValue(1);

        now.addAndGet(1);
        assertThat(adapter.getExtractedStages()).containsExactly(stage("s1"), stage("s2"));
        assertThat(reads).hasValue(2);
    }

    @Test
    void an_empty_log_is_cached_too() {
        stored = List.of();

        assertThat(adapter.getExtractedStages()).isEmpty();
        assertThat(adapter.getExtractedStages()).isEmpty();
        assertThat(reads).hasValue(1);
    }

    @Test
    void turning_maintenance_off_lists_what_was_loaded_at_once() {
        AtomicInteger writes = new AtomicInteger();
        var maintenance = new ExtractionLogEvictingUpdateMaintenanceAdapter(_ -> writes.incrementAndGet(), adapter);
        adapter.getExtractedStages();
        stored = List.of(stage("s1"), stage("s2"));

        maintenance.updateMaintenance(new UpdateMaintenancePersistencePayload(7L));
        assertThat(adapter.getExtractedStages()).containsExactly(stage("s1"));

        maintenance.updateMaintenance(new UpdateMaintenancePersistencePayload(null));
        assertThat(adapter.getExtractedStages()).containsExactly(stage("s1"), stage("s2"));
        assertThat(writes).hasValue(2);
    }

    private static FetchExtractionLogStageDTO stage(String id) {
        return new FetchExtractionLogStageDTO(id, "Stage", "Competition", "PT", 1L, 2L, 3L, List.of());
    }
}
