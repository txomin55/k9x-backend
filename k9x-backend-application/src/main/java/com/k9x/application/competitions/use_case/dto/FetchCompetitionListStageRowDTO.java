package com.k9x.application.competitions.use_case.dto;

import java.util.List;

/** A non-deleted stage of a {@link FetchCompetitionListRowDTO}, with every one of its events, deleted ones included. */
public record FetchCompetitionListStageRowDTO(String id, String name, long dateFrom, long dateTo,
                                              List<FetchCompetitionListEventRowDTO> events) {
}
