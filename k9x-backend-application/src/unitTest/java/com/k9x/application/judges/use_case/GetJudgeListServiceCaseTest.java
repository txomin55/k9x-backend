package com.k9x.application.judges.use_case;

import com.k9x.application.judges.port.GetJudgeListPersistencePort;
import com.k9x.application.judges.use_case.dto.JudgeDTO;
import com.k9x.domain.judges.aggregates.Judge;
import com.k9x.domain.exceptions.UnauthorizedResourceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetJudgeListServiceCaseTest {

    @Mock
    private GetJudgeListPersistencePort getJudgeListPersistencePort;

    private GetJudgeListServiceCase serviceCase;

    @BeforeEach
    void setUp() {
        serviceCase = new GetJudgeListServiceCase(getJudgeListPersistencePort);
    }

    @Test
    void throws_exception_when_user_is_not_organizer() {
        assertThatThrownBy(() -> serviceCase.getJudges("user-1", false, false, null))
                .isInstanceOf(UnauthorizedResourceException.class);
    }

    @Test
    void filters_by_country_when_one_is_given() {
        when(getJudgeListPersistencePort.getJudges(null, "ES")).thenReturn(List.of());

        serviceCase.getJudges("user-1", true, false, "ES");

        verify(getJudgeListPersistencePort).getJudges(null, "ES");
    }

    @Test
    void ignores_a_blank_country() {
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of());

        serviceCase.getJudges("user-1", true, false, "  ");

        verify(getJudgeListPersistencePort).getJudges(null, null);
    }

    @Test
    void fetches_only_created_judges_by_user_id_when_created_is_true() {
        when(getJudgeListPersistencePort.getJudges("user-1", null)).thenReturn(List.of());

        serviceCase.getJudges("user-1", true, true, null);

        verify(getJudgeListPersistencePort).getJudges("user-1", null);
    }

    @Test
    void fetches_all_judges_when_created_is_false() {
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of());

        serviceCase.getJudges("user-1", true, false, null);

        verify(getJudgeListPersistencePort).getJudges(null, null);
    }

    @Test
    void maps_judge_fields_to_dto_correctly() {
        Judge judge = new Judge("id-1", "Rex", "user-1", "ES", 0L, 0L, null);
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of(judge));

        List<JudgeDTO> result = serviceCase.getJudges("user-1", true, false, null);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo("id-1");
        assertThat(result.getFirst().name()).isEqualTo("Rex");
        assertThat(result.getFirst().country()).isEqualTo("ES");
    }

    @Test
    void leaves_out_the_anonymous_judges_for_anyone_but_support() {
        Judge real = new Judge("id-1", "Rex", "user-1", "ES", 0L, 0L, null);
        Judge unnumbered = new Judge("UNKNOWN", "UNKNOWN", "k9x.support@gmail.com", "UNKNOWN", 0L, 0L, null);
        Judge numbered = new Judge("UNKNOWN_3", "UNKNOWN_3", "k9x.support@gmail.com", "UNKNOWN", 0L, 0L, null);
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of(real, unnumbered, numbered));

        List<JudgeDTO> result = serviceCase.getJudges("user-1", true, false, null);

        assertThat(result).extracting(JudgeDTO::id).containsExactly("id-1");
    }

    @Test
    void keeps_the_anonymous_judges_for_support() {
        Judge real = new Judge("id-1", "Rex", "user-1", "ES", 0L, 0L, null);
        Judge numbered = new Judge("UNKNOWN_3", "UNKNOWN_3", "k9x.support@gmail.com", "UNKNOWN", 0L, 0L, null);
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of(real, numbered));

        List<JudgeDTO> result = serviceCase.getJudges("k9x.support@gmail.com", true, false, null);

        assertThat(result).extracting(JudgeDTO::id).containsExactly("id-1", "UNKNOWN_3");
    }

    @Test
    void keeps_a_real_judge_whose_name_merely_contains_unknown() {
        Judge judge = new Judge("UNKNOWN_SMITH", "Unknown Smith", "user-1", "GB", 0L, 0L, null);
        when(getJudgeListPersistencePort.getJudges(null, null)).thenReturn(List.of(judge));

        List<JudgeDTO> result = serviceCase.getJudges("user-1", true, false, null);

        assertThat(result).hasSize(1);
    }
}
