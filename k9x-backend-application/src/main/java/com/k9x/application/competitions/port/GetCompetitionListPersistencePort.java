package com.k9x.application.competitions.port;

import com.k9x.application.competitions.use_case.dto.FetchCompetitionListRowDTO;

import java.util.List;

public interface GetCompetitionListPersistencePort {

    /**
     * The non-deleted competitions owned by the creator, of that country when one is given, as a query
     * projection: no competitor or score row is loaded for the list. {@code startOfTodayUtcMillis} tells which
     * stages have not finished by date, the only ones whose events need the settled check.
     */
    List<FetchCompetitionListRowDTO> getCompetitions(String creator, String country, long startOfTodayUtcMillis);
}
