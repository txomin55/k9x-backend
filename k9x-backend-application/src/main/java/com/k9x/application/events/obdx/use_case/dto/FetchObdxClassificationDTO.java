package com.k9x.application.events.obdx.use_case.dto;

import com.k9x.domain.events.status.ClassificationCompetitorStatus;

import java.util.List;

public record FetchObdxClassificationDTO(Long scoresLastUpdate,
                                         List<FetchClassificationCompetitorDTO> competitors,
                                         String scoreCalculation,
                                         List<FetchObdxEventJudgeDTO> judges) {

    public FetchObdxClassificationDTO withEveryCompetitorSettled() {
        String settled = ClassificationCompetitorStatus.SETTLED.name();
        if (competitors == null || competitors.stream().allMatch(c -> settled.equals(c.status()))) {
            return this;
        }
        return new FetchObdxClassificationDTO(scoresLastUpdate,
                competitors.stream().map(c -> c.withStatus(settled)).toList(), scoreCalculation, judges);
    }
}
