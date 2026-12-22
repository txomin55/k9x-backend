package com.k9x.infrastructure.out.postgres.competitions;

import com.k9x.application.competitions.port.GetCompetitionListPersistencePort;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListEventRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListStageRowDTO;
import com.k9x.domain.competitions.aggregates.CompetitionExtraction;
import com.k9x.domain.competitions.aggregates.CompetitionSource;
import com.k9x.domain.events.aggregates.EventSnapshot;
import com.k9x.infrastructure.out.postgres.events.EventProjectionFields;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.Tables;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.tables.Competitions;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.tables.Events;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.tables.ExtractionMetadata;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.tables.Stages;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Query projection of the organizer's competition list, read from the tables instead of the competition
 * aggregate. Each event's competitor count and whether it holds any score are aggregated in SQL, so no
 * competitor or score row reaches the heap for the list itself: the support account owns every extracted
 * competition, and hydrating them read the whole score table — tens of thousands of rows — on every visit.
 *
 * <p>The one fact SQL cannot give cheaply is whether every competitor is settled: it is the domain's
 * exercise × judge matrix. It only matters for an event with competitors whose stage has not finished by date,
 * so only those few events are hydrated, through {@link CompetitionHydrator#hydrateEvents}, and the rule is
 * asked of the domain.
 */
public class GetCompetitionListJooqAdapter implements GetCompetitionListPersistencePort {

    private static final Competitions CO = Tables.COMPETITIONS;
    private static final Stages ST = Tables.STAGES;
    private static final Events EV = Tables.EVENTS;

    private final DSLContext dsl;
    private final CompetitionHydrator hydrator;

    public GetCompetitionListJooqAdapter(DSLContext dsl) {
        this.dsl = dsl;
        this.hydrator = new CompetitionHydrator(dsl);
    }

    @Override
    public List<FetchCompetitionListRowDTO> getCompetitions(String creator, String country,
                                                            long startOfTodayUtcMillis) {
        List<CompetitionRow> competitions = fetchCompetitions(creator, country);
        if (competitions.isEmpty()) {
            return List.of();
        }
        List<String> competitionIds = competitions.stream().map(CompetitionRow::id).toList();
        Map<String, CompetitionExtraction> extractions = fetchExtractions(competitionIds);
        List<StageRow> stages = fetchStages(competitionIds);
        Map<String, Long> dateToByStage = stages.stream().collect(Collectors.toMap(StageRow::id, StageRow::dateTo));
        List<EventRow> events = dateToByStage.isEmpty() ? List.of() : fetchEvents(dateToByStage.keySet());
        Set<String> settledEventIds = fetchSettledEventIds(events.stream()
                .filter(e -> e.deletedAt() == null && e.competitorCount() > 0
                        && dateToByStage.get(e.stageId()) >= startOfTodayUtcMillis)
                .map(EventRow::id)
                .toList());

        Map<String, List<FetchCompetitionListEventRowDTO>> eventsByStage = new LinkedHashMap<>();
        events.forEach(e -> eventsByStage.computeIfAbsent(e.stageId(), _ -> new ArrayList<>())
                .add(new FetchCompetitionListEventRowDTO(e.id(), e.name(), e.discipline(), e.deletedAt(),
                        e.rankScore(), e.hasAnyScore(), settledEventIds.contains(e.id()))));
        Map<String, List<FetchCompetitionListStageRowDTO>> stagesByCompetition = new LinkedHashMap<>();
        stages.forEach(s -> stagesByCompetition.computeIfAbsent(s.competitionId(), _ -> new ArrayList<>())
                .add(new FetchCompetitionListStageRowDTO(s.id(), s.name(), s.dateFrom(), s.dateTo(),
                        eventsByStage.getOrDefault(s.id(), List.of()))));

        return competitions.stream()
                .map(c -> new FetchCompetitionListRowDTO(c.id(), c.name(), c.description(), c.country(),
                        c.address(), CompetitionSource.fromStored(c.source()), extractions.get(c.id()),
                        stagesByCompetition.getOrDefault(c.id(), List.of())))
                .toList();
    }

    private List<CompetitionRow> fetchCompetitions(String creator, String country) {
        return dsl.select(CO.ID, CO.NAME, CO.DESCRIPTION, CO.COUNTRY, CO.ADDRESS, CO.SOURCE)
                .from(CO)
                .where(CO.CREATOR.eq(creator))
                .and(CO.DELETED_AT.isNull())
                .and(country == null ? DSL.noCondition() : CO.COUNTRY.eq(country))
                .fetch(r -> new CompetitionRow(r.get(CO.ID), r.get(CO.NAME), r.get(CO.DESCRIPTION),
                        r.get(CO.COUNTRY), r.get(CO.ADDRESS), r.get(CO.SOURCE)));
    }

    /**
     * A competition can be extracted more than once — a re-collection from a better source — so only the most
     * recent extraction is kept: it is the one that describes the data currently loaded.
     */
    private Map<String, CompetitionExtraction> fetchExtractions(List<String> competitionIds) {
        ExtractionMetadata em = Tables.EXTRACTION_METADATA;
        Map<String, CompetitionExtraction> result = new LinkedHashMap<>();
        dsl.select(em.COMPETITION_ID, em.EXTRACTION_ID, em.SOURCE, em.EXTRACTION_TIMESTAMP, em.TYPE,
                        em.RESTRICTED, em.CREATED_AT)
                .from(em)
                .where(em.COMPETITION_ID.in(competitionIds))
                .orderBy(em.EXTRACTION_TIMESTAMP.asc())
                .forEach(r -> result.put(r.get(em.COMPETITION_ID), new CompetitionExtraction(
                        r.get(em.EXTRACTION_ID), r.get(em.SOURCE), r.get(em.EXTRACTION_TIMESTAMP),
                        r.get(em.TYPE), Boolean.TRUE.equals(r.get(em.RESTRICTED)), r.get(em.CREATED_AT))));
        return result;
    }

    /** The non-deleted stages: a deleted one is neither listed nor counted in the competition status. */
    private List<StageRow> fetchStages(List<String> competitionIds) {
        return dsl.select(ST.ID, ST.NAME, ST.COMPETITION_ID, ST.DATE_FROM, ST.DATE_TO)
                .from(ST)
                .where(ST.COMPETITION_ID.in(competitionIds))
                .and(ST.DELETED_AT.isNull())
                .orderBy(ST.DATE_FROM.asc())
                .fetch(r -> new StageRow(r.get(ST.ID), r.get(ST.NAME), r.get(ST.COMPETITION_ID),
                        r.get(ST.DATE_FROM), r.get(ST.DATE_TO)));
    }

    /** Every event of the stages, deleted ones included: the stage status accounts for them. */
    private List<EventRow> fetchEvents(Set<String> stageIds) {
        return dsl.select(EV.ID, EV.NAME, EV.DISCIPLINE, EV.STAGE_ID, EV.DELETED_AT, EV.RANK_SCORE,
                        EventProjectionFields.COMPETITOR_COUNT, EventProjectionFields.HAS_ANY_SCORE)
                .from(EV)
                .where(EV.STAGE_ID.in(stageIds))
                .orderBy(EV.CREATED_AT.asc(), EV.ID.asc())
                .fetch(r -> new EventRow(r.get(EV.ID), r.get(EV.NAME), r.get(EV.DISCIPLINE), r.get(EV.STAGE_ID),
                        r.get(EV.DELETED_AT), r.get(EV.RANK_SCORE), r.get(EventProjectionFields.COMPETITOR_COUNT),
                        Boolean.TRUE.equals(r.get(EventProjectionFields.HAS_ANY_SCORE))));
    }

    private Set<String> fetchSettledEventIds(List<String> runningEventIds) {
        return hydrator.hydrateEvents(runningEventIds).stream()
                .filter(EventSnapshot::allCompetitorsSettled)
                .map(EventSnapshot::id)
                .collect(Collectors.toSet());
    }

    private record CompetitionRow(String id, String name, String description, String country, String address,
                                  String source) {
    }

    private record StageRow(String id, String name, String competitionId, long dateFrom, long dateTo) {
    }

    private record EventRow(String id, String name, String discipline, String stageId, Long deletedAt,
                            Integer rankScore, int competitorCount, boolean hasAnyScore) {
    }
}
