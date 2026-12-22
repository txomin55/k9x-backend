package com.k9x.domain.competitions.aggregates;

import com.k9x.domain.competitions.status.CompetitionLifecycle;
import com.k9x.domain.competitions.status.CompetitionStatus;

import com.k9x.domain.stages.aggregates.StageSnapshot;

import java.util.List;

public record CompetitionSnapshot(
        String id,
        String name,
        String creator,
        String organizerName,
        String country,
        String description,
        String address,
        Double coordAlt,
        Double coordLong,
        CompetitionSource source,
        CompetitionExtraction extractionMetadata,
        long lastUpdate,
        long createdAt,
        Long deletedAt,
        List<StageSnapshot> stages
) {

    public CompetitionSnapshot {
        source = source == null ? CompetitionSource.API : source;
    }

    /**
     * Provenance to surface to the reader, {@code null} for competitions created through the app. An EXTRACTION
     * competition with no metadata row still yields {@link CompetitionExtraction#UNKNOWN}: the warning does not
     * depend on anybody having written down where the data came from.
     */
    public CompetitionExtraction extraction() {
        return CompetitionExtraction.surfaced(source, extractionMetadata);
    }

    /** Lifecycle status, resolved by {@link CompetitionLifecycle#status} over its non-deleted stages. */
    public CompetitionStatus status(long now) {
        return CompetitionLifecycle.status(deletedAt, stages == null ? List.of() : stages.stream()
                .filter(s -> s.deletedAt() == null)
                .map(s -> s.status(now))
                .toList());
    }
}
