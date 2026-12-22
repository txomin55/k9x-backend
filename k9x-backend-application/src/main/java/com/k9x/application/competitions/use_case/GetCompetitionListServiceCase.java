package com.k9x.application.competitions.use_case;

import com.k9x.application.competitions.port.GetCompetitionListPersistencePort;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListEventRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListStageRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchEventDTO;
import com.k9x.application.competitions.use_case.dto.FetchStageDTO;
import com.k9x.application.notifications.port.GetStageNotificationsPersistencePort;
import com.k9x.application.notifications.use_case.dto.StageNotificationDTO;
import com.k9x.application.utils.auth.AuthAssertions;
import com.k9x.application.utils.date.DateUtils;
import com.k9x.application.utils.stages.StageProximity;
import com.k9x.domain.competitions.aggregates.CompetitionExtraction;
import com.k9x.domain.competitions.status.CompetitionLifecycle;
import com.k9x.domain.disciplines.obdx.ObdxRank;
import com.k9x.domain.events.status.EventLifecycle;
import com.k9x.domain.events.status.EventStatus;
import com.k9x.domain.shared.UtcDates;
import com.k9x.domain.stages.status.StageLifecycle;
import com.k9x.domain.stages.status.StageStatus;

import java.util.List;
import java.util.Map;

/**
 * The organizer's competition list, read from a query projection instead of the competition aggregate: the
 * persistence side gives each event the few facts the lifecycle rules need, so {@link EventLifecycle},
 * {@link StageLifecycle} and {@link CompetitionLifecycle} resolve the statuses without loading any competitor or
 * score. The support account owns every extracted competition, so hydrating the aggregates here meant reading
 * the whole score table on each visit.
 */
public class GetCompetitionListServiceCase {

    private final GetCompetitionListPersistencePort getCompetitionListPersistencePort;
    private final GetStageNotificationsPersistencePort getStageNotificationsPersistencePort;

    public GetCompetitionListServiceCase(GetCompetitionListPersistencePort getCompetitionListPersistencePort,
                                         GetStageNotificationsPersistencePort getStageNotificationsPersistencePort) {
        this.getCompetitionListPersistencePort = getCompetitionListPersistencePort;
        this.getStageNotificationsPersistencePort = getStageNotificationsPersistencePort;
    }

    public List<FetchCompetitionDTO> getCompetitions(String userId, boolean organizer, String country) {
        AuthAssertions.assertOrganizer(organizer, userId);

        long now = DateUtils.nowUtcMillis();
        List<FetchCompetitionListRowDTO> competitions = getCompetitionListPersistencePort.getCompetitions(
                userId, country == null || country.isBlank() ? null : country, UtcDates.startOfUtcDay(now));
        // One query for every stage in the response: announcements are read outside the aggregate, and doing
        // it per stage would be an N+1.
        Map<String, List<StageNotificationDTO>> notificationsByStage =
                getStageNotificationsPersistencePort.getByStageIds(competitions.stream()
                        .flatMap(competition -> competition.stages().stream())
                        .map(FetchCompetitionListStageRowDTO::id)
                        .toList());
        return competitions.stream()
                .sorted((a, b) -> compareByNearestStage(a, b, now))
                .map(competition -> toDto(competition, now, notificationsByStage))
                .toList();
    }

    /**
     * Orders competitions by the "public stages" proximity rule: each competition is represented by
     * its nearest stage (the stage that sorts first under {@link StageProximity}), and competitions are
     * then compared by that representative stage. Competitions with no active stage sort last.
     */
    private int compareByNearestStage(FetchCompetitionListRowDTO a, FetchCompetitionListRowDTO b, long now) {
        Long aNearest = nearestStageDateFrom(a, now);
        Long bNearest = nearestStageDateFrom(b, now);
        if (aNearest == null || bNearest == null) {
            if (aNearest == null && bNearest == null) {
                return 0;
            }
            return aNearest == null ? 1 : -1;
        }
        return StageProximity.compareByProximity(aNearest, bNearest, now);
    }

    private Long nearestStageDateFrom(FetchCompetitionListRowDTO competition, long now) {
        return competition.stages().stream()
                .map(FetchCompetitionListStageRowDTO::dateFrom)
                .min((x, y) -> StageProximity.compareByProximity(x, y, now))
                .orElse(null);
    }

    private FetchCompetitionDTO toDto(FetchCompetitionListRowDTO competition, long now,
                                      Map<String, List<StageNotificationDTO>> notificationsByStage) {
        List<FetchStageDTO> stages = competition.stages().stream()
                .map(stage -> toStageDto(stage, now, notificationsByStage))
                .toList();
        return new FetchCompetitionDTO(
                competition.id(),
                competition.name(),
                competition.description(),
                competition.country(),
                competition.address(),
                CompetitionLifecycle.status(null,
                        stages.stream().map(stage -> StageStatus.valueOf(stage.status())).toList()).name(),
                CompetitionExtraction.surfaced(competition.source(), competition.extraction()),
                stages);
    }

    private FetchStageDTO toStageDto(FetchCompetitionListStageRowDTO stage, long now,
                                     Map<String, List<StageNotificationDTO>> notificationsByStage) {
        StageStatus stageStatus = StageLifecycle.status(null, now, stage.dateFrom(), stage.dateTo(),
                () -> stage.events().stream().map(event -> eventStatus(event, stage, now)).toList(),
                () -> stage.events().stream().anyMatch(FetchCompetitionListEventRowDTO::hasAnyScore));
        return new FetchStageDTO(
                stage.id(),
                stage.name(),
                stage.dateFrom(),
                stage.dateTo(),
                stageStatus.name(),
                stage.events().stream()
                        .filter(event -> event.deletedAt() == null)
                        .map(event -> new FetchEventDTO(event.id(), event.name(), event.discipline(),
                                eventStatus(event, stage, now).name(),
                                event.rankScore() == null ? null : ObdxRank.labelFromScore(event.rankScore())))
                        .toList(),
                notificationsByStage.getOrDefault(stage.id(), List.of()));
    }

    private static EventStatus eventStatus(FetchCompetitionListEventRowDTO event,
                                           FetchCompetitionListStageRowDTO stage, long now) {
        return EventLifecycle.status(event.deletedAt(), now, stage.dateTo(),
                event::allCompetitorsSettled, event::hasAnyScore);
    }
}
