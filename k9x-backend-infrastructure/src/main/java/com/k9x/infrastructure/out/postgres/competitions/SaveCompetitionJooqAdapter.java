package com.k9x.infrastructure.out.postgres.competitions;

import com.k9x.application.competitions.port.SaveCompetitionPersistencePort;
import com.k9x.domain.competitions.aggregates.CompetitionAggregate;
import com.k9x.domain.competitions.aggregates.CompetitionSource;
import com.k9x.domain.competitions.commands.*;
import com.k9x.domain.competitions.commands.ObdxCompetitorItem;
import com.k9x.domain.competitions.commands.ObdxExerciseItem;
import com.k9x.domain.competitions.commands.ObdxJudgeItem;
import com.k9x.infrastructure.out.postgres.jooq.generated.k9x.Tables;
import org.jooq.DSLContext;

import java.math.BigDecimal;
import java.util.List;

import static com.k9x.infrastructure.out.postgres.jooq.generated.obdx.Tables.*;

/**
 * Persists a {@link CompetitionAggregate} by replaying its pending changes, emitting only the SQL
 * affected by each change. Atomicity is provided by the surrounding use-case transaction (opened by
 * the transactional advisor over {@code com.k9x.application..use_case}), so all changes replayed here
 * commit or roll back together with the rest of the use case. This adapter therefore issues plain
 * statements on the transaction-aware {@link DSLContext} and does not open its own transaction.
 */
public class SaveCompetitionJooqAdapter implements SaveCompetitionPersistencePort {

    private final DSLContext dsl;

    public SaveCompetitionJooqAdapter(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void save(CompetitionAggregate competition) {
        for (CompetitionChange change : competition.pendingChanges()) {
            apply(dsl, change);
        }
    }

    private void apply(DSLContext ctx, CompetitionChange change) {
        switch (change) {
            case CompetitionCreated c -> insertCompetition(ctx, c);
            case CompetitionUpdated c -> updateCompetition(ctx, c);
            case CompetitionDeleted c -> softDeleteCompetition(ctx, c);
            case StageCreated c -> insertStage(ctx, c);
            case StageUpdated c -> updateStage(ctx, c);
            case StageDeleted c -> softDeleteStage(ctx, c);
            case EventCreated c -> insertEvent(ctx, c);
            case EventDeleted c -> softDeleteEvent(ctx, c);
            case DogEnrolled c -> insertCompetitor(ctx, c);
            case ObdxEventInfoUpdated c -> updateObdxEventInfo(ctx, c);
            case ScoreUpdated c -> upsertScore(ctx, c);
            case YellowCardRegistered c -> registerYellowCard(ctx, c);
            case RedCardRegistered c -> registerRedCard(ctx, c);
            case CompetitorNotCompetingUpdated c -> updateCompetitorNotCompeting(ctx, c);
            default ->
                    throw new UnsupportedOperationException("Unsupported change type: " + change.getClass().getSimpleName());
        }
    }

    private void insertEvent(DSLContext ctx, EventCreated c) {
        ctx.insertInto(Tables.EVENTS)
                .set(Tables.EVENTS.ID, c.id())
                .set(Tables.EVENTS.NAME, c.name())
                .set(Tables.EVENTS.STAGE_ID, c.stageId())
                .set(Tables.EVENTS.DISCIPLINE, c.discipline())
                .set(Tables.EVENTS.CREATOR, c.creator())
                .set(Tables.EVENTS.CREATED_AT, c.createdAt())
                .set(Tables.EVENTS.LAST_UPDATE, c.createdAt())
                .execute();
    }

    private void softDeleteEvent(DSLContext ctx, EventDeleted c) {
        ctx.update(Tables.EVENTS)
                .set(Tables.EVENTS.DELETED_AT, c.deletedAt())
                .where(Tables.EVENTS.ID.eq(c.id()))
                .execute();
    }

    private void insertCompetitor(DSLContext ctx, DogEnrolled c) {
        ctx.insertInto(EVENT_COMPETITORS)
                .set(EVENT_COMPETITORS.EVENT_ID, c.eventId())
                .set(EVENT_COMPETITORS.DOG_IDENTIFICATION, c.dogIdentification())
                .set(EVENT_COMPETITORS.VERIFIED, false)
                .set(EVENT_COMPETITORS.BIH, c.bih())
                .set(EVENT_COMPETITORS.PRIMER, c.primer())
                .set(EVENT_COMPETITORS.START_NUMBER, c.startNumber())
                .set(EVENT_COMPETITORS.HANDLER, c.dogSnapshot().handler())
                .set(EVENT_COMPETITORS.COUNTRY, c.dogSnapshot().country())
                .set(EVENT_COMPETITORS.TEAM, c.dogSnapshot().team())
                .set(EVENT_COMPETITORS.LAST_UPDATE, c.lastUpdate())
                .execute();
    }

    private void upsertScore(DSLContext ctx, ScoreUpdated c) {
        ctx.insertInto(EVENT_SCORES)
                .set(EVENT_SCORES.EVENT_ID, c.eventId())
                .set(EVENT_SCORES.EXERCISE_ID, c.exerciseId())
                .set(EVENT_SCORES.JUDGE_ID, c.judgeId())
                .set(EVENT_SCORES.DOG_IDENTIFICATION, c.dogIdentification())
                .set(EVENT_SCORES.SCORE, c.score())
                .set(EVENT_SCORES.CREATED_AT, c.lastUpdate())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .onConflict(EVENT_SCORES.EVENT_ID, EVENT_SCORES.EXERCISE_ID, EVENT_SCORES.JUDGE_ID, EVENT_SCORES.DOG_IDENTIFICATION)
                .doUpdate()
                .set(EVENT_SCORES.SCORE, c.score())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .execute();
    }

    /**
     * A yellow card can be registered before any score exists for that exercise×judge×dog, so this is an
     * upsert: inserts a scoreless row stamped with the card if none exists yet, otherwise just stamps the
     * card (and last_update) onto the existing row without touching its score.
     */
    private void registerYellowCard(DSLContext ctx, YellowCardRegistered c) {
        ctx.insertInto(EVENT_SCORES)
                .set(EVENT_SCORES.EVENT_ID, c.eventId())
                .set(EVENT_SCORES.EXERCISE_ID, c.exerciseId())
                .set(EVENT_SCORES.JUDGE_ID, c.judgeId())
                .set(EVENT_SCORES.DOG_IDENTIFICATION, c.dogIdentification())
                .set(EVENT_SCORES.SCORE, (BigDecimal) null)
                .set(EVENT_SCORES.YELLOW_CARD, c.lastUpdate())
                .set(EVENT_SCORES.CREATED_AT, c.lastUpdate())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .onConflict(EVENT_SCORES.EVENT_ID, EVENT_SCORES.EXERCISE_ID, EVENT_SCORES.JUDGE_ID, EVENT_SCORES.DOG_IDENTIFICATION)
                .doUpdate()
                .set(EVENT_SCORES.YELLOW_CARD, c.lastUpdate())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .execute();
    }

    /**
     * A red card can be registered before any score exists for that exercise×judge×dog, so this is an
     * upsert: inserts a scoreless row stamped with the card if none exists yet, otherwise just stamps the
     * card (and last_update) onto the existing row without touching its score.
     */
    private void registerRedCard(DSLContext ctx, RedCardRegistered c) {
        ctx.insertInto(EVENT_SCORES)
                .set(EVENT_SCORES.EVENT_ID, c.eventId())
                .set(EVENT_SCORES.EXERCISE_ID, c.exerciseId())
                .set(EVENT_SCORES.JUDGE_ID, c.judgeId())
                .set(EVENT_SCORES.DOG_IDENTIFICATION, c.dogIdentification())
                .set(EVENT_SCORES.SCORE, (BigDecimal) null)
                .set(EVENT_SCORES.RED_CARD, c.lastUpdate())
                .set(EVENT_SCORES.CREATED_AT, c.lastUpdate())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .onConflict(EVENT_SCORES.EVENT_ID, EVENT_SCORES.EXERCISE_ID, EVENT_SCORES.JUDGE_ID, EVENT_SCORES.DOG_IDENTIFICATION)
                .doUpdate()
                .set(EVENT_SCORES.RED_CARD, c.lastUpdate())
                .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                .execute();
    }

    private void updateObdxEventInfo(DSLContext ctx, ObdxEventInfoUpdated c) {
        ctx.update(Tables.EVENTS)
                .set(Tables.EVENTS.NAME, c.name())
                .set(Tables.EVENTS.ENROLLMENT_DEADLINE, c.enrollmentDeadline())
                .set(Tables.EVENTS.LAST_UPDATE, c.lastUpdate())
                .set(Tables.EVENTS.AWARDS, c.awards() == null ? null : c.awards().toArray(String[]::new))
                .set(Tables.EVENTS.RANK_SCORE, c.rankScore())
                .where(Tables.EVENTS.ID.eq(c.eventId()))
                .execute();

        // The OBDX settings row is born with the first update of the event, not with its creation, so this is
        // an upsert rather than an update.
        ctx.insertInto(EVENT_INFO)
                .set(EVENT_INFO.EVENT_ID, c.eventId())
                .set(EVENT_INFO.CONFIGURATION_ID, c.configurationId())
                .set(EVENT_INFO.SCORE_CALCULATION, c.scoreCalculation().name())
                .set(EVENT_INFO.COMMISSIONER, c.commissioner())
                .set(EVENT_INFO.CATEGORY, c.category() == null ? null : c.category().name())
                .set(EVENT_INFO.LAST_UPDATE, c.lastUpdate())
                .onConflict(EVENT_INFO.EVENT_ID)
                .doUpdate()
                .set(EVENT_INFO.CONFIGURATION_ID, c.configurationId())
                .set(EVENT_INFO.SCORE_CALCULATION, c.scoreCalculation().name())
                .set(EVENT_INFO.COMMISSIONER, c.commissioner())
                .set(EVENT_INFO.CATEGORY, c.category() == null ? null : c.category().name())
                .set(EVENT_INFO.LAST_UPDATE, c.lastUpdate())
                .execute();

        List<String> newExerciseIds = c.exercises().stream().map(ObdxExerciseItem::exerciseId).toList();
        List<String> newJudgeIds = c.judges().stream().map(ObdxJudgeItem::judgeId).toList();
        List<String> newDogIdentifications = c.competitors().stream().map(ObdxCompetitorItem::dogIdentification).toList();

        ctx.deleteFrom(EVENT_SCORES)
                .where(EVENT_SCORES.EVENT_ID.eq(c.eventId()))
                .and(EVENT_SCORES.EXERCISE_ID.notIn(newExerciseIds)
                        .or(EVENT_SCORES.JUDGE_ID.notIn(newJudgeIds))
                        .or(EVENT_SCORES.DOG_IDENTIFICATION.notIn(newDogIdentifications)))
                .execute();

        ctx.deleteFrom(EVENT_COMPETITORS).where(EVENT_COMPETITORS.EVENT_ID.eq(c.eventId())).execute();
        for (ObdxCompetitorItem competitor : c.competitors()) {
            ctx.insertInto(EVENT_COMPETITORS)
                    .set(EVENT_COMPETITORS.EVENT_ID, c.eventId())
                    .set(EVENT_COMPETITORS.DOG_IDENTIFICATION, competitor.dogIdentification())
                    .set(EVENT_COMPETITORS.START_NUMBER, competitor.startNumber())
                    .set(EVENT_COMPETITORS.COMPETITOR_NUMBER, competitor.competitorNumber())
                    .set(EVENT_COMPETITORS.VERIFIED, competitor.verified())
                    .set(EVENT_COMPETITORS.NOT_COMPETING, competitor.notCompeting())
                    .set(EVENT_COMPETITORS.BIH, competitor.bih())
                    .set(EVENT_COMPETITORS.PRIMER, competitor.primer())
                    .set(EVENT_COMPETITORS.RESERVE, competitor.reserve())
                    .set(EVENT_COMPETITORS.HANDLER, competitor.dogSnapshot().handler())
                    .set(EVENT_COMPETITORS.COUNTRY, competitor.dogSnapshot().country())
                    .set(EVENT_COMPETITORS.TEAM, competitor.dogSnapshot().team())
                    .set(EVENT_COMPETITORS.LAST_UPDATE, c.lastUpdate())
                    .execute();
        }

        ctx.deleteFrom(EVENT_EXERCISES).where(EVENT_EXERCISES.EVENT_ID.eq(c.eventId())).execute();
        for (ObdxExerciseItem exercise : c.exercises()) {
            ctx.insertInto(EVENT_EXERCISES)
                    .set(EVENT_EXERCISES.EVENT_ID, c.eventId())
                    .set(EVENT_EXERCISES.EXERCISE_ID, exercise.exerciseId())
                    .set(EVENT_EXERCISES.POSITION, exercise.position())
                    .set(EVENT_EXERCISES.TAGS, exercise.tags())
                    .set(EVENT_EXERCISES.JUDGES, exercise.judges())
                    .set(EVENT_EXERCISES.LAST_UPDATE, c.lastUpdate())
                    .execute();
        }

        ctx.deleteFrom(EVENT_JUDGES).where(EVENT_JUDGES.EVENT_ID.eq(c.eventId())).execute();
        for (ObdxJudgeItem judge : c.judges()) {
            ctx.insertInto(EVENT_JUDGES)
                    .set(EVENT_JUDGES.EVENT_ID, c.eventId())
                    .set(EVENT_JUDGES.JUDGE_ID, judge.judgeId())
                    .set(EVENT_JUDGES.COLLECTOR_ID, judge.collectorId())
                    .set(EVENT_JUDGES.MAIN_JUDGE, judge.mainJudge())
                    .set(EVENT_JUDGES.LAST_UPDATE, c.lastUpdate())
                    .execute();
        }

        for (ObdxCompetitorItem competitor : c.competitors()) {
            for (ObdxExerciseItem exercise : c.exercises()) {
                for (ObdxJudgeItem judge : c.judges()) {
                    ctx.insertInto(EVENT_SCORES)
                            .set(EVENT_SCORES.EVENT_ID, c.eventId())
                            .set(EVENT_SCORES.DOG_IDENTIFICATION, competitor.dogIdentification())
                            .set(EVENT_SCORES.EXERCISE_ID, exercise.exerciseId())
                            .set(EVENT_SCORES.JUDGE_ID, judge.judgeId())
                            .set(EVENT_SCORES.SCORE, (BigDecimal) null)
                            .set(EVENT_SCORES.CREATED_AT, c.lastUpdate())
                            .set(EVENT_SCORES.LAST_UPDATE, c.lastUpdate())
                            .onConflict(EVENT_SCORES.EVENT_ID, EVENT_SCORES.EXERCISE_ID,
                                    EVENT_SCORES.JUDGE_ID, EVENT_SCORES.DOG_IDENTIFICATION)
                            .doNothing()
                            .execute();
                }
            }
        }
    }

    private void updateCompetitorNotCompeting(DSLContext ctx, CompetitorNotCompetingUpdated c) {
        ctx.update(EVENT_COMPETITORS)
                .set(EVENT_COMPETITORS.NOT_COMPETING, c.notCompeting())
                .set(EVENT_COMPETITORS.LAST_UPDATE, c.lastUpdate())
                .where(EVENT_COMPETITORS.EVENT_ID.eq(c.eventId())
                        .and(EVENT_COMPETITORS.DOG_IDENTIFICATION.eq(c.dogIdentification())))
                .execute();
    }

    private void insertCompetition(DSLContext ctx, CompetitionCreated c) {
        ctx.insertInto(Tables.COMPETITIONS)
                .set(Tables.COMPETITIONS.ID, c.id())
                .set(Tables.COMPETITIONS.NAME, c.name())
                .set(Tables.COMPETITIONS.COUNTRY, "")
                // Anything created through the app is API by definition; EXTRACTION only ever comes from the ETL,
                // which writes straight to the database.
                .set(Tables.COMPETITIONS.SOURCE, CompetitionSource.API.name())
                .set(Tables.COMPETITIONS.CREATOR, c.creator())
                .set(Tables.COMPETITIONS.CREATED_AT, c.createdAt())
                .set(Tables.COMPETITIONS.LAST_UPDATE, c.createdAt())
                .execute();
    }

    private void updateCompetition(DSLContext ctx, CompetitionUpdated c) {
        ctx.update(Tables.COMPETITIONS)
                .set(Tables.COMPETITIONS.NAME, c.name())
                .set(Tables.COMPETITIONS.DESCRIPTION, c.description())
                .set(Tables.COMPETITIONS.COUNTRY, c.country())
                .set(Tables.COMPETITIONS.ADDRESS, c.address())
                .set(Tables.COMPETITIONS.COORD_ALT, c.coordAlt())
                .set(Tables.COMPETITIONS.COORD_LONG, c.coordLong())
                .set(Tables.COMPETITIONS.LAST_UPDATE, c.lastUpdate())
                .where(Tables.COMPETITIONS.ID.eq(c.id()))
                .execute();
    }

    private void softDeleteCompetition(DSLContext ctx, CompetitionDeleted c) {
        ctx.update(Tables.COMPETITIONS)
                .set(Tables.COMPETITIONS.DELETED_AT, c.deletedAt())
                .where(Tables.COMPETITIONS.ID.eq(c.id()))
                .execute();
    }

    private void insertStage(DSLContext ctx, StageCreated c) {
        ctx.insertInto(Tables.STAGES)
                .set(Tables.STAGES.ID, c.id())
                .set(Tables.STAGES.NAME, c.name())
                .set(Tables.STAGES.COMPETITION_ID, c.competitionId())
                .set(Tables.STAGES.DATE_FROM, c.dateFrom())
                .set(Tables.STAGES.DATE_TO, c.dateTo())
                .set(Tables.STAGES.CREATOR, c.creator())
                .set(Tables.STAGES.CREATED_AT, c.createdAt())
                .set(Tables.STAGES.LAST_UPDATE, c.createdAt())
                .execute();
    }

    private void updateStage(DSLContext ctx, StageUpdated c) {
        ctx.update(Tables.STAGES)
                .set(Tables.STAGES.NAME, c.name())
                .set(Tables.STAGES.DATE_FROM, c.dateFrom())
                .set(Tables.STAGES.DATE_TO, c.dateTo())
                .set(Tables.STAGES.LAST_UPDATE, c.lastUpdate())
                .where(Tables.STAGES.ID.eq(c.id()))
                .execute();
    }

    private void softDeleteStage(DSLContext ctx, StageDeleted c) {
        ctx.update(Tables.STAGES)
                .set(Tables.STAGES.DELETED_AT, c.deletedAt())
                .where(Tables.STAGES.ID.eq(c.id()))
                .execute();
    }
}
