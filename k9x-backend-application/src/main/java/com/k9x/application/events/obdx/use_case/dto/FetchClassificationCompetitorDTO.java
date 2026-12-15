package com.k9x.application.events.obdx.use_case.dto;

import java.math.BigDecimal;
import java.util.List;

public record FetchClassificationCompetitorDTO(
        String dogIdentification, String dogName, String breed, String owner, String handler, String team, String country,
        Short startOrder, Short competitorNumber, int position, BigDecimal totalScore, BigDecimal scoreRating,
        boolean tied, String status,
        Boolean bih, Boolean reserve, boolean notCompeting, List<FetchClassificationExerciseScoreDTO> exercises,
        List<String> awards, String qualification, BigDecimal rankScore) {

    public FetchClassificationCompetitorDTO {
        awards = awards == null ? List.of() : awards;
    }

    public FetchClassificationCompetitorDTO withStatus(String newStatus) {
        return new FetchClassificationCompetitorDTO(dogIdentification, dogName, breed, owner, handler, team, country,
                startOrder, competitorNumber, position, totalScore, scoreRating, tied, newStatus, bih, reserve,
                notCompeting, exercises, awards, qualification, rankScore);
    }
}
