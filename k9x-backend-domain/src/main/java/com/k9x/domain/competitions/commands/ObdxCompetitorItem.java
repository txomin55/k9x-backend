package com.k9x.domain.competitions.commands;

import com.k9x.domain.events.valueobjects.CompetitorDogSnapshot;

public record ObdxCompetitorItem(String dogIdentification, short startNumber, Short competitorNumber, Boolean verified,
                                 boolean bih, String primer, boolean reserve, boolean notCompeting,
                                 CompetitorDogSnapshot dogSnapshot) {

    public ObdxCompetitorItem {
        dogSnapshot = dogSnapshot == null ? CompetitorDogSnapshot.EMPTY : dogSnapshot;
    }

    public ObdxCompetitorItem withPreservedState(Boolean verified, boolean notCompeting, CompetitorDogSnapshot snapshot) {
        return new ObdxCompetitorItem(dogIdentification, startNumber, competitorNumber, verified, bih, primer, reserve,
                notCompeting, snapshot);
    }
}
