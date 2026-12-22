package com.k9x.infrastructure.out.cache;

import com.k9x.application.extractions.port.GetExtractedCompetitionsPersistencePort;
import com.k9x.application.extractions.use_case.dto.FetchExtractionLogStageDTO;
import com.k9x.application.utils.date.DateUtils;

import java.util.List;
import java.util.function.LongSupplier;

/**
 * Keeps the extraction log in memory for {@link #TTL_MILLIS}. The endpoint is public and always answers with every
 * imported trial, so without this each request, a bot's included, would read them all and count against the
 * database's egress quota. Its rows practically only change with an ETL load, which ends by turning maintenance
 * off: {@link ExtractionLogEvictingUpdateMaintenanceAdapter} empties it then.
 *
 * <p>Reading and evicting share a lock: requests that find it expired at once make a single read, and a read that
 * started before an eviction cannot store its old rows after it.
 */
public class ExtractionLogCacheAdapter implements GetExtractedCompetitionsPersistencePort {

    static final long TTL_MILLIS = 60 * 60 * 1_000;

    private record Cached(List<FetchExtractionLogStageDTO> stages, long readAt) {}

    private final GetExtractedCompetitionsPersistencePort delegate;
    private final LongSupplier clock;
    private Cached cached;

    public ExtractionLogCacheAdapter(GetExtractedCompetitionsPersistencePort delegate) {
        this(delegate, DateUtils::nowUtcMillis);
    }

    ExtractionLogCacheAdapter(GetExtractedCompetitionsPersistencePort delegate, LongSupplier clock) {
        this.delegate = delegate;
        this.clock = clock;
    }

    @Override
    public synchronized List<FetchExtractionLogStageDTO> getExtractedStages() {
        long now = clock.getAsLong();
        if (cached == null || now - cached.readAt() >= TTL_MILLIS) {
            cached = new Cached(List.copyOf(delegate.getExtractedStages()), now);
        }
        return cached.stages();
    }

    public synchronized void evict() {
        cached = null;
    }
}
