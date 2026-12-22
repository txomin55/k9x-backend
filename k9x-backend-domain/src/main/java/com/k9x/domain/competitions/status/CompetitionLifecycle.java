package com.k9x.domain.competitions.status;

import com.k9x.domain.stages.status.StageStatus;

import java.util.List;

/**
 * The competition lifecycle rule as a pure function over its stages' statuses, shared by
 * {@link com.k9x.domain.competitions.aggregates.CompetitionSnapshot} and the query projections that list
 * competitions without hydrating them.
 */
public final class CompetitionLifecycle {

    private CompetitionLifecycle() {
    }

    /**
     * Derived from the statuses of its non-deleted stages: FINISHED when they are all finished, STARTED when
     * any is to-start or started, otherwise CREATED (also with no stage at all).
     */
    public static CompetitionStatus status(Long deletedAt, List<StageStatus> activeStageStatuses) {
        if (deletedAt != null) {
            return CompetitionStatus.DELETED;
        }
        if (activeStageStatuses.isEmpty()) {
            return CompetitionStatus.CREATED;
        }
        if (activeStageStatuses.stream().allMatch(s -> s == StageStatus.FINISHED)) {
            return CompetitionStatus.FINISHED;
        }
        if (activeStageStatuses.stream().anyMatch(s -> s == StageStatus.TO_START || s == StageStatus.STARTED)) {
            return CompetitionStatus.STARTED;
        }
        return CompetitionStatus.CREATED;
    }
}
