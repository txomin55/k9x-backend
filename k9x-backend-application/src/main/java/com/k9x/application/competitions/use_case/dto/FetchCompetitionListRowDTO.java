package com.k9x.application.competitions.use_case.dto;

import com.k9x.domain.competitions.aggregates.CompetitionExtraction;
import com.k9x.domain.competitions.aggregates.CompetitionSource;

import java.util.List;

/**
 * One competition of the organizer's list, read as a query projection instead of the competition aggregate:
 * its non-deleted stages, each with the facts the lifecycle rules need. {@code extraction} is the stored
 * metadata, {@code null} when there is none; {@link CompetitionExtraction#surfaced} decides what is shown.
 */
public record FetchCompetitionListRowDTO(String id, String name, String description, String country,
                                         String address, CompetitionSource source,
                                         CompetitionExtraction extraction,
                                         List<FetchCompetitionListStageRowDTO> stages) {
}
