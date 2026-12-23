# Trials

What anyone can see of the trials, without signing in: the stages, the classification of an event and the rankings it is
part of. In the API, a trial is a stage.

What every endpoint shares, such as the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /stages](#get-stages) | List the stages |
| [GET /stages/{id}](#get-stagesid) | A stage, with its events and their competitors |
| [GET /events/{eventId}/classification](#get-eventseventidclassification) | The classification of an event |
| [GET /stages/{id}/events/{eventId}/rankings](#get-stagesideventseventidrankings) | The rankings an event is part of |

## Status of an event and of a stage

It is not stored: it is worked out in each request. Days are counted in UTC. The first line that applies is the status:

| Status | Event | Stage |
|---|---|---|
| `FINISHED` | The last day of its stage has passed, or it has competitors and none has anything left to be scored | Its last day has passed, or it has events and all of them are finished |
| `STARTED` | It has at least one score | One of its events has at least one score |
| `TO_START` | - | Its first day has arrived |
| `CREATED` | Any other case | Any other case |

A competitor has nothing left to be scored when every assigned judge has scored every exercise, when they are
[disqualified](scoring.md#what-scores-and-cards-share), when they do not compete, or when the event was imported with only
their final score.

Deleted events are not shown, but they still count for the status of their stage. A deleted event is never finished, so a
stage that has one is only finished when its last day has passed. The scores of a deleted event also make the stage
`STARTED`.

## How a classification is kept

A classification goes through two phases.

**While it can change**, it is calculated from the scores when somebody asks for it. Two caches in memory avoid doing it in
each request:

| Cache | Keeps | For |
|---|---|---|
| Event | The event, its stage and competition, and its competitors, judges and scores | 30 seconds |
| Result | The points and positions already calculated | 30 seconds |

The second is filled from the first, so a change that does not empty them can take up to a minute to be seen. They are
emptied for an event, once the change is saved, when:
- a score is saved, a card is given or a competitor is marked as not competing,
- a dog is enrolled in the event, or the event is updated or deleted.

They are not emptied when the data of a judge, a dog, a stage or a competition changes, or when a judge is deleted.

**Once the stage is over**, a job stores the result for good. It is called the snapshot.

- It runs every day at 01:00 UTC. It takes the events that are not deleted, whose stage ended on an earlier day and that
  have no snapshot yet. An event that finishes before the last day of its stage waits until then.
- In one transaction for each event, it stores the whole result, the position, points and ranking score of each
  competitor, and the ranking score of each dog, which feeds its K9X index. If one event fails, it goes on with the others,
  and tries that one again the next day.
- From then on, the stored result is what is answered, and no score is read. No endpoint changes or deletes it.

| Always up to date, even with a snapshot | Fixed in the snapshot |
|---|---|
| The names of the event, stage, competition and configuration, the letter of the event, its status, and where imported data comes from | The competitors and their data, the judges, the scores, the cards, the points, the positions, the awards and the qualifications |

Between the end of the stage and the next run of the job, it is still calculated.

## Restricted results

Some imported competitions come from a source that does not allow its results to be published again. Everything is stored
and calculated as usual, but it is answered without the points, and `extraction` says `restricted` and does not name the
source.

---

## GET /stages

Lists the stages with a summary of their events.

**Who:** anyone.
**Code:** `GetStages` → `GetStageListServiceCase` → `StageLifecycle`

**Use case**
1. Reads the stages that are not deleted and whose competition is not deleted either, with the filters that were asked for.
2. Sorts them: first the ones that start today or later, the nearest first; then the ones that started before today, the
   most recent first.
3. Works out the [status](#status-of-an-event-and-of-a-stage) of each stage and event, and whether enrolment is open. It is
   open until the day of the event's deadline, included, and never once the stage is `TO_START` or `STARTED`. An event with
   no deadline is not open.
4. Adds the messages sent about each stage, the newest first, and whether any of its events is part of a ranking.

**Receives:** three optional filters. `from` and `to` limit the start of the stage, both included, in milliseconds.
`country` is the country of the competition, compared exactly as it is stored. A blank one is ignored.
**Answers:** 200 with a list. Each stage has its competition, place, dates, organizer, `status`, `notifications`,
`includesRankings`, `extraction` if it was imported, and its events, without the deleted ones. `competitors` is the number
of dogs in the event, accepted or not. `rank` is the [letter of the event](../obdx-rank-score.md), empty if it has no
ranking score.

There are no errors of its own.

**Reads:** the stages that match, with no pages, and their events, messages and where they come from. Also the events of
every ranking. Without filters, that is every stage not deleted. The number of queries does not depend on the number of
stages. It only reads scores for the events of stages that are not over, to know if they are finished. Not cached.
**Also:** nothing.

---

## GET /stages/{id}

A stage, with its events and the competitors of each one.

**Who:** anyone.
**Code:** `GetStage` → `GetStageServiceCase` → `StageLifecycle`

**Use case**
1. Finds the stage, and checks that it exists and that it is not deleted, in that order.
2. Works out the status and whether enrolment is open, as in [the list](#get-stages).
3. Adds the messages sent about the stage, the newest first.

**Receives:** only the `id`, in the path.
**Answers:** 200 with the stage and its events, without the deleted ones. What matters about them:
- The competitors are sorted by starting order. `verified` says if the organizer accepted them; the ones still waiting are
  also there.
- Handler, team and country are the ones the dog had when it joined the event. If they were not kept, the current ones.
- The rest of the data of the dog is the current one. If the dog was deleted, it is empty, and only the identification is
  left.
- `configuration` has its id as its name when a newer version of the same configuration exists.

| Error | When |
|---|---|
| 404 | The stage does not exist |
| 412 | The stage is deleted |

**Reads:** the stage, its events, their competitors and its messages. While the stage is not over, also the scores of its
events. Not cached.
**Also:** nothing.

---

## GET /events/{eventId}/classification

The classification of an event: the position of each competitor, their points, and the scores and cards behind them.

**Who:** anyone.
**Code:** `GetEventClassification` → `GetEventClassificationServiceCase` → `GetObdxClassificationServiceCase`

**Use case**
1. Finds the event, and checks that it exists and that it is not deleted, in that order.
2. If there is a [snapshot](#how-a-classification-is-kept), takes the result from it. If not, takes it from the cache or
   calculates it.
3. Works out the [status](#status-of-an-event-and-of-a-stage) of the event. If it is finished, every competitor is shown as
   `SETTLED`.
4. If the results are [restricted](#restricted-results), takes out the points.

How it is calculated:
- **Exercise:** the average of its judges, multiplied by the coefficient of the exercise. With `MID_AVG`, and at least four
  scores, the highest and the lowest are left out, and are marked with `applies` false. A yellow card takes 10 points from
  the exercise, down to 0 at most.
- **Total:** the sum of the exercises. If the event was imported with only the final score, that is the total.
- **Order:** first the competitors without a red card, then the ones with one, and last the ones who do not compete. Inside
  each group, by total. The tie-break exercises of the configuration decide between equal totals. If they are still equal,
  they share the position, and `tied` is true for all of them but the first.
- **Qualification:** the highest one that the total reaches, `NC` if it reaches none, or `DISQ` if the competitor is
  disqualified or does not compete. It is empty when there are no scores, or when the configuration has no qualifications.
- **CACOB and CACIOB**, if the event gives them: to the first, if its dog has three FCI generations confirmed and more than
  80% of the points. The reserve goes to the next one that meets the same, or to the first that does if the winner does
  not.

The ranking score of each competitor is calculated at the same time, and stored with the snapshot, but it is not in the
answer. How it works is in [obdx-competitor-event-score.md](../obdx-competitor-event-score.md), and the letter of the event
in [obdx-rank-score.md](../obdx-rank-score.md). Both documents are in Spanish.

**Receives:** only the `eventId`, in the path.
**Answers:** 200 with the event, its stage, competition and configuration, `status`, `rank`, `lastUpdated` (the time of the
last score, empty if there is none), the judges and the competitors, by position. What matters about them:
- `status` is `PENDING` with no scores yet, `LIVE` once they have one, and `SETTLED` when they have them all, are disqualified
  or do not compete. Exercises scored for the whole group, such as the stays, and the general impression do not count for
  this.
- In each exercise, `exerciseScore` is what the competitor got and `totalScore` the most they could get.
- With no exercises that have a judge, the competitors are not shown, unless they have a final score.
- When the results are restricted, the points, percentages and qualifications are empty. The positions, the cards and the
  `totalScore` of each exercise stay.

| Error | When |
|---|---|
| 404 | The event does not exist, or it has no snapshot and no configuration yet |
| 412 | The event is deleted, or it uses `MID_AVG`, has no snapshot and has fewer than four judges |

**Reads:** with a snapshot, one row with the event and one with the snapshot. Without it, the event with its competitors,
exercises, judges and scores, but nothing from other events. What is cached, and for how long, is in
[How a classification is kept](#how-a-classification-is-kept). The snapshot is not cached: it is read in each request.
**Also:** nothing.

---

## GET /stages/{id}/events/{eventId}/rankings

The rankings that an event is part of.

**Who:** anyone. A signed-in user gets more: see the answer.
**Code:** `GetEventRankings` → `GetEventRankingsServiceCase` → `RankingIds`

**Use case**
1. Reads the rankings that have the event, by name.
2. If the user is not signed in, takes out the `id` of the rankings that do not belong to a competition. The ones that
   belong to a competition are those whose id starts with `ranking_competition`.

**Receives:** `id` and `eventId`, in the path. Only `eventId` is used: the stage is not checked.
**Answers:** 200 with a list of `id` and `name`. For a visitor, `id` is empty in the rankings that do not belong to a
competition. The list is empty if the event is in no ranking, and also if it does not exist.

There are no errors of its own.

**Reads:** the rankings that have the event, in one query. Not cached.
**Also:** nothing.
