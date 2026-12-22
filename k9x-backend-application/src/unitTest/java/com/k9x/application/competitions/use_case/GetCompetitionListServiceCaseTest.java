package com.k9x.application.competitions.use_case;

import com.k9x.application.competitions.port.GetCompetitionListPersistencePort;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListEventRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListStageRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchEventDTO;
import com.k9x.application.notifications.port.GetStageNotificationsPersistencePort;
import com.k9x.application.utils.date.DateUtils;
import com.k9x.domain.competitions.aggregates.CompetitionExtraction;
import com.k9x.domain.competitions.aggregates.CompetitionSource;
import com.k9x.domain.exceptions.UnauthorizedResourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GetCompetitionListServiceCaseTest {

    private static final long DAY = 24L * 60 * 60 * 1000;

    @Mock
    private GetCompetitionListPersistencePort getCompetitionListPersistencePort;

    @Mock
    private GetStageNotificationsPersistencePort getStageNotificationsPersistencePort;

    private GetCompetitionListServiceCase serviceCase;

    @BeforeEach
    void setUp() {
        serviceCase = new GetCompetitionListServiceCase(getCompetitionListPersistencePort,
                getStageNotificationsPersistencePort);
    }

    private static FetchCompetitionListRowDTO competition(String id, List<FetchCompetitionListStageRowDTO> stages) {
        return competition(id, CompetitionSource.API, null, stages);
    }

    private static FetchCompetitionListRowDTO competition(String id, CompetitionSource source,
                                                          CompetitionExtraction extraction,
                                                          List<FetchCompetitionListStageRowDTO> stages) {
        return new FetchCompetitionListRowDTO(id, "World Cup", "desc", "ES", "Calle Mayor 1", source, extraction,
                stages);
    }

    private static FetchCompetitionListStageRowDTO stage(String id, long dateFrom, long dateTo,
                                                         List<FetchCompetitionListEventRowDTO> events) {
        return new FetchCompetitionListStageRowDTO(id, "Stage " + id, dateFrom, dateTo, events);
    }

    private static FetchCompetitionListEventRowDTO event(String id, Long deletedAt, boolean hasAnyScore,
                                                         boolean allCompetitorsSettled) {
        return new FetchCompetitionListEventRowDTO(id, id, "OBDX", deletedAt, null, hasAnyScore,
                allCompetitorsSettled);
    }

    private void returns(FetchCompetitionListRowDTO... competitions) {
        when(getCompetitionListPersistencePort.getCompetitions(eq("user-1"), any(), anyLong()))
                .thenReturn(List.of(competitions));
    }

    @Test
    void throws_exception_when_user_is_not_organizer() {
        assertThatThrownBy(() -> serviceCase.getCompetitions("user-1", false, null))
                .isInstanceOf(UnauthorizedResourceException.class);

        verifyNoInteractions(getCompetitionListPersistencePort);
    }

    @Test
    void asks_the_persistence_side_for_the_country_and_the_start_of_today() {
        long before = DateUtils.nowUtcMillis();
        returns();

        serviceCase.getCompetitions("user-1", true, "ES");

        verify(getCompetitionListPersistencePort).getCompetitions(eq("user-1"), eq("ES"),
                longThat(startOfToday -> startOfToday <= before && startOfToday > before - DAY
                        && startOfToday % DAY == 0));
    }

    @Test
    void ignores_a_blank_country() {
        returns();

        serviceCase.getCompetitions("user-1", true, "   ");

        verify(getCompetitionListPersistencePort).getCompetitions(eq("user-1"), isNull(), anyLong());
    }

    @Test
    void maps_empty_competition_as_created() {
        returns(competition("comp-1", List.of()));

        List<FetchCompetitionDTO> result = serviceCase.getCompetitions("user-1", true, null);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo("comp-1");
        assertThat(result.getFirst().status()).isEqualTo("CREATED");
        assertThat(result.getFirst().extraction()).isNull();
        assertThat(result.getFirst().stages()).isEmpty();
    }

    @Test
    void resolves_event_and_stage_status_from_the_domain_rules() {
        long now = DateUtils.nowUtcMillis();
        FetchCompetitionListStageRowDTO running = stage("running", now - DAY, now + DAY, List.of(
                event("event-created", null, false, false),
                event("event-started", null, true, false),
                event("event-settled", null, true, true)));
        returns(competition("comp-1", List.of(running)));

        FetchCompetitionDTO competition = serviceCase.getCompetitions("user-1", true, null).getFirst();

        assertThat(competition.stages().getFirst().events()).extracting(FetchEventDTO::status)
                .containsExactly("CREATED", "STARTED", "FINISHED");
        assertThat(competition.stages().getFirst().status()).isEqualTo("STARTED");
        assertThat(competition.status()).isEqualTo("STARTED");
    }

    @Test
    void drops_deleted_events_from_the_list_but_they_keep_the_stage_from_finishing() {
        long now = DateUtils.nowUtcMillis();
        FetchCompetitionListStageRowDTO running = stage("running", now + DAY, now + 2 * DAY, List.of(
                event("event-settled", null, true, true),
                event("event-deleted", 1L, false, false)));
        returns(competition("comp-1", List.of(running)));

        FetchCompetitionDTO competition = serviceCase.getCompetitions("user-1", true, null).getFirst();

        assertThat(competition.stages().getFirst().events()).extracting(FetchEventDTO::id)
                .containsExactly("event-settled");
        assertThat(competition.stages().getFirst().status()).isEqualTo("STARTED");
    }

    @Test
    void maps_competition_with_finished_stage_as_finished() {
        // dateTo = 0L (1970) is strictly before today's UTC day -> FINISHED stage -> FINISHED competition.
        returns(competition("comp-1", List.of(stage("stage-1", 0L, 0L, List.of()))));

        List<FetchCompetitionDTO> result = serviceCase.getCompetitions("user-1", true, null);

        assertThat(result.getFirst().status()).isEqualTo("FINISHED");
        assertThat(result.getFirst().stages()).hasSize(1);
    }

    @Test
    void surfaces_unknown_provenance_for_an_extracted_competition_without_metadata() {
        returns(competition("comp-1", CompetitionSource.EXTRACTION, null, List.of()));

        assertThat(serviceCase.getCompetitions("user-1", true, null).getFirst().extraction())
                .isEqualTo(CompetitionExtraction.UNKNOWN);
    }

    @Test
    void orders_competitions_by_nearest_stage_proximity() {
        long now = DateUtils.nowUtcMillis();
        // upcoming-soon (nearest upcoming) should win, then upcoming-later, then most-recent-past,
        // then older-past, then a competition with no stages.
        returns(competition("older-past", List.of(stage("a", now - 30 * DAY, now - 30 * DAY, List.of()))),
                competition("no-stages", List.of()),
                competition("upcoming-later", List.of(stage("b", now + 30 * DAY, now + 30 * DAY, List.of()))),
                competition("recent-past", List.of(stage("c", now - 2 * DAY, now - 2 * DAY, List.of()))),
                competition("upcoming-soon", List.of(stage("d", now + 2 * DAY, now + 2 * DAY, List.of()))));

        List<FetchCompetitionDTO> result = serviceCase.getCompetitions("user-1", true, null);

        assertThat(result).extracting(FetchCompetitionDTO::id)
                .containsExactly("upcoming-soon", "upcoming-later", "recent-past", "older-past", "no-stages");
    }

    @Test
    void reads_the_announcements_of_every_listed_stage_in_one_query() {
        long now = DateUtils.nowUtcMillis();
        returns(competition("comp-1", List.of(stage("s1", now, now, List.of()), stage("s2", now, now, List.of()))));

        serviceCase.getCompetitions("user-1", true, null);

        verify(getStageNotificationsPersistencePort).getByStageIds(List.of("s1", "s2"));
    }
}
