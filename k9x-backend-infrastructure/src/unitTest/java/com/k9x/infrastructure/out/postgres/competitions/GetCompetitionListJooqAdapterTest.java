package com.k9x.infrastructure.out.postgres.competitions;

import com.k9x.application.competitions.use_case.dto.FetchCompetitionListEventRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListRowDTO;
import com.k9x.application.competitions.use_case.dto.FetchCompetitionListStageRowDTO;
import com.k9x.domain.competitions.aggregates.CompetitionSource;
import com.k9x.infrastructure.out.postgres.events.EventProjectionFields;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.Tables;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GetCompetitionListJooqAdapterTest {

    private static final long TODAY = 1_800_000_000_000L;

    private static final Field<?>[] COMPETITION_FIELDS = {
            Tables.COMPETITIONS.ID, Tables.COMPETITIONS.NAME, Tables.COMPETITIONS.DESCRIPTION,
            Tables.COMPETITIONS.COUNTRY, Tables.COMPETITIONS.ADDRESS, Tables.COMPETITIONS.SOURCE
    };

    private static final Field<?>[] STAGE_FIELDS = {
            Tables.STAGES.ID, Tables.STAGES.NAME, Tables.STAGES.COMPETITION_ID, Tables.STAGES.DATE_FROM,
            Tables.STAGES.DATE_TO
    };

    private static final Field<?>[] EVENT_FIELDS = {
            Tables.EVENTS.ID, Tables.EVENTS.NAME, Tables.EVENTS.DISCIPLINE, Tables.EVENTS.STAGE_ID,
            Tables.EVENTS.DELETED_AT, Tables.EVENTS.RANK_SCORE, EventProjectionFields.COMPETITOR_COUNT,
            EventProjectionFields.HAS_ANY_SCORE
    };

    private final List<String> sqls = new ArrayList<>();
    private final List<List<Object>> bindings = new ArrayList<>();

    /**
     * One extracted competition with two stages: "past" finished before today, "running" ends after today. The
     * running stage has a live event with competitors, an empty one and a deleted one.
     */
    private DSLContext dsl() {
        MockDataProvider provider = ctx -> {
            String sql = ctx.sql().toLowerCase();
            sqls.add(sql);
            bindings.add(List.of(ctx.bindings()));
            DSLContext mock = DSL.using(SQLDialect.POSTGRES);
            if (sql.startsWith("select \"k9x\".\"competitions\".\"id\"")) {
                Result<Record> result = mock.newResult(COMPETITION_FIELDS);
                Record r = mock.newRecord(COMPETITION_FIELDS);
                r.set(Tables.COMPETITIONS.ID, "comp-1");
                r.set(Tables.COMPETITIONS.NAME, "World Cup");
                r.set(Tables.COMPETITIONS.COUNTRY, "ES");
                r.set(Tables.COMPETITIONS.SOURCE, "EXTRACTION");
                result.add(r);
                return new MockResult[]{new MockResult(1, result)};
            }
            if (sql.startsWith("select \"k9x\".\"stages\".\"id\"")) {
                Result<Record> result = mock.newResult(STAGE_FIELDS);
                result.add(stage(mock, "past", TODAY - 10, TODAY - 5));
                result.add(stage(mock, "running", TODAY - 1, TODAY + 5));
                return new MockResult[]{new MockResult(2, result)};
            }
            if (sql.startsWith("select \"k9x\".\"events\".\"id\", \"k9x\".\"events\".\"name\"")) {
                Result<Record> result = mock.newResult(EVENT_FIELDS);
                result.add(event(mock, "evt-past", "past", 12, true, null));
                result.add(event(mock, "evt-running", "running", 3, true, null));
                result.add(event(mock, "evt-empty", "running", 0, false, null));
                result.add(event(mock, "evt-deleted", "running", 4, false, 99L));
                return new MockResult[]{new MockResult(4, result)};
            }
            return new MockResult[]{new MockResult(0, mock.newResult())};
        };
        return DSL.using(new MockConnection(provider), SQLDialect.POSTGRES);
    }

    private static Record stage(DSLContext mock, String id, long from, long to) {
        Record r = mock.newRecord(STAGE_FIELDS);
        r.set(Tables.STAGES.ID, id);
        r.set(Tables.STAGES.NAME, "Stage " + id);
        r.set(Tables.STAGES.COMPETITION_ID, "comp-1");
        r.set(Tables.STAGES.DATE_FROM, from);
        r.set(Tables.STAGES.DATE_TO, to);
        return r;
    }

    private static Record event(DSLContext mock, String id, String stageId, int competitors, boolean scored,
                                Long deletedAt) {
        Record r = mock.newRecord(EVENT_FIELDS);
        r.set(Tables.EVENTS.ID, id);
        r.set(Tables.EVENTS.NAME, "Event " + id);
        r.set(Tables.EVENTS.DISCIPLINE, "obdx");
        r.set(Tables.EVENTS.STAGE_ID, stageId);
        r.set(Tables.EVENTS.DELETED_AT, deletedAt);
        r.set(EventProjectionFields.COMPETITOR_COUNT, competitors);
        r.set(EventProjectionFields.HAS_ANY_SCORE, scored);
        return r;
    }

    @Test
    void filters_the_creator_and_deleted_competitions_in_sql() {
        new GetCompetitionListJooqAdapter(dsl()).getCompetitions("creator-1", null, TODAY);

        assertThat(sqls.getFirst())
                .contains("\"k9x\".\"competitions\".\"creator\" = ?")
                .contains("\"k9x\".\"competitions\".\"deleted_at\" is null")
                .doesNotContain("\"country\" =");
        assertThat(bindings.getFirst()).contains("creator-1");
    }

    @Test
    void filters_the_country_in_sql_when_one_is_given() {
        new GetCompetitionListJooqAdapter(dsl()).getCompetitions("creator-1", "ES", TODAY);

        assertThat(sqls.getFirst()).contains("\"k9x\".\"competitions\".\"country\" = ?");
        assertThat(bindings.getFirst()).contains("ES");
    }

    @Test
    void leaves_deleted_stages_out_in_sql() {
        new GetCompetitionListJooqAdapter(dsl()).getCompetitions("creator-1", null, TODAY);

        assertThat(sqls).filteredOn(s -> s.startsWith("select \"k9x\".\"stages\".\"id\""))
                .singleElement().asString().contains("\"k9x\".\"stages\".\"deleted_at\" is null");
    }

    @Test
    void aggregates_competitor_count_and_any_score_in_sql_instead_of_loading_them() {
        List<FetchCompetitionListRowDTO> competitions =
                new GetCompetitionListJooqAdapter(dsl()).getCompetitions("creator-1", null, TODAY);

        assertThat(sqls).filteredOn(s -> s.startsWith("select \"k9x\".\"events\".\"id\", \"k9x\".\"events\".\"name\""))
                .singleElement().asString()
                .contains("count(*)")
                .contains("exists")
                .contains("\"obdx\".\"event_scores\".\"score\" is not null");
        FetchCompetitionListRowDTO competition = competitions.getFirst();
        assertThat(competition.source()).isEqualTo(CompetitionSource.EXTRACTION);
        assertThat(competition.stages()).extracting(FetchCompetitionListStageRowDTO::id)
                .containsExactly("past", "running");
        FetchCompetitionListEventRowDTO past = competition.stages().getFirst().events().getFirst();
        assertThat(past.hasAnyScore()).isTrue();
        assertThat(competition.stages().get(1).events()).extracting(FetchCompetitionListEventRowDTO::id)
                .containsExactly("evt-running", "evt-empty", "evt-deleted");
    }

    @Test
    void only_hydrates_live_events_with_competitors_whose_stage_has_not_finished_by_date() {
        new GetCompetitionListJooqAdapter(dsl()).getCompetitions("creator-1", null, TODAY);

        // The hydrator's event query (it joins obdx.event_info) is the only one that can lead to score rows,
        // and it is scoped to the running event alone: the past one is FINISHED by date, the empty one has
        // nobody to settle and the deleted one is DELETED.
        List<Integer> hydrations = new ArrayList<>();
        for (int i = 0; i < sqls.size(); i++) {
            if (sqls.get(i).contains("\"obdx\".\"event_info\"")) {
                hydrations.add(i);
            }
        }
        assertThat(hydrations).hasSize(1);
        assertThat(bindings.get(hydrations.getFirst())).contains("evt-running")
                .doesNotContain("evt-past", "evt-empty", "evt-deleted");
    }

    @Test
    void returns_nothing_without_further_queries_when_the_creator_has_no_competitions() {
        MockDataProvider empty = ctx -> {
            sqls.add(ctx.sql());
            return new MockResult[]{new MockResult(0, DSL.using(SQLDialect.POSTGRES).newResult(COMPETITION_FIELDS))};
        };

        List<FetchCompetitionListRowDTO> competitions = new GetCompetitionListJooqAdapter(
                DSL.using(new MockConnection(empty), SQLDialect.POSTGRES)).getCompetitions("creator-1", null, TODAY);

        assertThat(competitions).isEmpty();
        assertThat(sqls).hasSize(1);
    }
}
