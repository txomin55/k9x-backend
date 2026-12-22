package com.k9x.application.competitions.use_case.dto;

/**
 * One event of a {@link FetchCompetitionListStageRowDTO}, deleted ones included: the stage status needs them, the
 * list drops them. It carries the facts the lifecycle rules need instead of the scores themselves:
 * {@code hasAnyScore} is aggregated in SQL, and {@code allCompetitorsSettled} is only worked out for events with
 * competitors whose stage has not finished by date — for the rest the date alone decides.
 */
public record FetchCompetitionListEventRowDTO(String id, String name, String discipline, Long deletedAt,
                                              Integer rankScore, boolean hasAnyScore,
                                              boolean allCompetitorsSettled) {
}
