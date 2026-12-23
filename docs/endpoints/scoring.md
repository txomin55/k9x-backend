# Scoring

Taking the scores of an event while it is held: which events a user collects, the scores, the competitors who do not
compete, and the yellow and red cards.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /secured/collections](#get-securedcollections) | List the events the user collects scores for |
| [GET /secured/events/{id}/collections](#get-securedeventsidcollections) | The scores of an event, to fill them in |
| [PUT /secured/obdx/events/{eventId}/score](#put-securedobdxeventseventidscore) | Save a score |
| [PUT /secured/obdx/events/{eventId}/not-competing](#put-securedobdxeventseventidnot-competing) | Say that a competitor does not compete, or that they do |
| [PUT /secured/events/{eventId}/yellow-card](#put-securedeventseventidyellow-card) | Give a yellow card |
| [PUT /secured/events/{eventId}/red-card](#put-securedeventseventidred-card) | Give a red card |
| [GET /secured/events/{eventId}/{competitorId}/yellow-cards](#get-securedeventseventidcompetitoridyellow-cards) | The yellow cards of a competitor |
| [GET /secured/events/{eventId}/{competitorId}/red-card](#get-securedeventseventidcompetitoridred-card) | The red card of a competitor |

## What scores and cards share

**The collector.** Each judge of an event can have a collector: the user who writes down that judge's scores and cards.
The collector does not need to be an organizer. The creator of the event can do it for any judge.

**The checks.** Saving a score and giving a card check the same things, in this order:

1. The event exists.
2. The user created the event, or is the collector of the judge in the request. If not, the answer is a **412**, not a
   401.
3. Only for a score: the value is one of those the exercise allows.
4. The event is not deleted.
5. Today is one of the days of the stage, from the first to the last, both included. Days are counted in UTC. This also
   applies to the creator of the event.
6. The judge is assigned to that exercise in the event.

Each endpoint adds its own checks after these.

**Where they are kept.** There is one row for each event, exercise, judge and dog. It holds the score, the yellow card
and the red card. Each one is saved without touching the other two.

**Disqualified.** A competitor with a red card, or with two yellow cards, is disqualified and gets no more scores.

**What they read.** The whole competition of the event: its stages, events, competitors, judges and scores. If the user
did not create the event, also the collector of the judge. Not cached.

**What they cause.** The cached classification of the event is emptied, so the next request calculates it again. Nobody
is notified. How the classification is calculated and stored is in [trials.md](trials.md#how-a-classification-is-kept).

---

## GET /secured/collections

Lists the events that the user can collect scores for today.

**Who:** any signed-in user.
**Code:** `GetCollections` → `GetCollectionListServiceCase`

**Use case**
1. Reads the events where the user is the collector of at least one judge, and whose stage is being held today. The first
   and the last day of the stage are included, in UTC.
2. Leaves out what is deleted: the event, its stage, its competition or the judge.
3. Groups the judges by event.

The creator of an event does not see it here unless they are also a collector.

**Receives:** nothing.
**Answers:** 200 with a list of events: the names of the competition, the stage and the event, `eventId`, `discipline`,
`judges` and `status`. `judges` has only the ones the user collects for. `status` is always `OPEN`. The list has no
particular order, and is empty if there are none.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** one query, with one row for each event and judge of the user. Not cached.
**Also:** nothing.

---

## GET /secured/events/{id}/collections

The competitors of an event with their scores, exercise by exercise and judge by judge.

**Who:** the creator of the event, and the collectors of its judges.
**Code:** `GetCollection` → `GetCollectionServiceCase` → `GetObdxCollectionServiceCase`

**Use case**
1. Finds the event, and checks that it is not deleted.
2. Unless the user created the event, checks that the last day of the stage has not passed, in UTC.
3. Decides which judges the user sees: all of them for the creator, and only their own for a collector. A user with none
   gets a 412.
4. Reads the competitors, the exercises and the scores. It keeps the exercises that have at least one of those judges,
   and the scores of those judges.
5. Adds the scores that the configuration of the event allows.

**Receives:** only the `id` of the event, in the path.
**Answers:** 200 with the names of the competition and the event, the discipline, `configuration` (its name and the
allowed scores) and the competitors, by starting order. What matters about them:
- Each exercise has one entry for each judge the user sees, even for a judge who is not assigned to it. `score` is empty
  if there is none yet.
- `status` is `ENROLLED`, `PENDING_ENROLL_ACCEPT` or `NOT_COMPETING`.
- `scoresAllowed` is false if the competitor is disqualified or does not compete. It counts the cards of every judge, not
  only the ones the user sees.
- Handler, team and country are the ones the dog had when it joined the event. If they were not kept, the current ones.
- Deleted dogs are left out.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The event does not exist, or it has no configuration yet |
| 412 | The event is deleted, or the user did not create it and either its stage is over or they are not a collector of any of its judges |

**Reads:** the whole competition, and then the judges, competitors, exercises and scores of the event. Not cached. The
allowed scores are in files that are loaded when the backend starts.
**Also:** nothing.

---

## PUT /secured/obdx/events/{eventId}/score

Saves the score that a judge gives to a competitor in an exercise. If there was one, it is replaced.

**Who:** the collector of the judge, and the creator of the event.
**Code:** `UpdateObdxScore` → `UpdateObdxScoreServiceCase` → `CompetitionAggregate.updateScore`

**Use case**
1. Makes [the checks that scores and cards share](#what-scores-and-cards-share).
2. Checks that the competitor is not disqualified, and then that they are not marked as not competing.
3. Saves the score.

**Receives:** `judgeId`, `exerciseId`, `dogIdentification` and `score`. The event is the one in the path: the `eventId` of
the body is ignored. `score` is required, so a score can be changed but not removed.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The event does not exist, or the exercise is not in any configuration |
| 412 | The user is neither the collector nor the creator, the score is missing or not allowed, the event is deleted, the stage has not started or is over, the judge is not assigned to the exercise, or the competitor is disqualified or not competing |
| 500 | The dog is missing or does not exist |

**Reads:** [the whole competition](#what-scores-and-cards-share). It writes one row.
**Also:** empties the cached classification of the event. The first score starts the event, which can no longer be updated
or deleted. When every competitor has all their scores, is disqualified or does not compete, the event is finished; its
scores can still be corrected until the last day of the stage.

---

## PUT /secured/obdx/events/{eventId}/not-competing

Marks a competitor as not competing, or takes the mark off.

**Who:** the organizer who created the event.
**Code:** `UpdateObdxEventNotCompeting` → `UpdateNotCompetingServiceCase` → `CompetitionAggregate.updateCompetitorNotCompeting`

**Use case**
1. Checks that the user is an organizer.
2. Finds the event, and checks that it is not deleted and that the user created it, in that order.
3. Finds the competitor in the event.
4. When marking, checks that they were not marked already. Taking the mark off is always accepted.
5. Saves the mark. The scores the competitor had are kept.

It does not depend on the dates of the stage.

**Receives:** `dogIdentification` and `notCompeting` (false if missing).
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the event |
| 404 | The event does not exist, or the dog is not in it |
| 412 | The event is deleted, or the competitor is already marked as not competing |

**Reads:** the whole competition of the event. Not cached. It writes one row.
**Also:** empties the cached classification of the event. There, the competitor goes to the end, after the disqualified
ones, and has nothing left to be scored, so the event can become finished. If the classification is
[already stored](trials.md#how-a-classification-is-kept), it does not change. Nobody is notified.

---

## PUT /secured/events/{eventId}/yellow-card

Gives a competitor a yellow card, from a judge and in an exercise. The second one in the event also gives them a red card.

**Who:** the collector of the judge, and the creator of the event.
**Code:** `RegisterObdxYellowCard` → `RegisterObdxYellowCardServiceCase` → `CompetitionAggregate.registerYellowCard`

**Use case**
1. Makes [the checks that scores and cards share](#what-scores-and-cards-share).
2. Checks that the same judge has not already given the competitor a yellow card in the same exercise.
3. Saves the card, with the time. It does not need a score.
4. If the competitor already had a yellow card in the event, from any judge and in any exercise, and has no red card, also
   saves a red card with the same judge and exercise.

A competitor who is already disqualified or not competing can still get a card. There is no endpoint to take a card back.

**Receives:** `judgeId`, `exerciseId` and `dogIdentification`.
**Answers:** 200 with no content. It does not say whether there was also a red card.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The event does not exist |
| 412 | The user is neither the collector nor the creator, the event is deleted, the stage has not started or is over, the judge is not assigned to the exercise, or that judge already gave them a yellow card in it |
| 500 | The dog is missing or does not exist |

**Reads:** [the whole competition](#what-scores-and-cards-share). It writes one row.
**Also:** empties the cached classification of the event. There, the exercise loses 10 points, but never goes below 0. More
than one yellow card in the same exercise still takes 10. The second card of the event disqualifies the competitor, with
the same effects as a [red card](#put-securedeventseventidred-card).

---

## PUT /secured/events/{eventId}/red-card

Gives a competitor a red card, from a judge and in an exercise. It disqualifies them.

**Who:** the collector of the judge, and the creator of the event.
**Code:** `RegisterObdxRedCard` → `RegisterObdxRedCardServiceCase` → `CompetitionAggregate.registerRedCard`

**Use case**
1. Makes [the checks that scores and cards share](#what-scores-and-cards-share).
2. Checks that the competitor has no red card in the event, from any judge.
3. Saves the card, with the time. It does not need a score.

There is no endpoint to take a card back.

**Receives:** `judgeId`, `exerciseId` and `dogIdentification`.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The event does not exist |
| 412 | The user is neither the collector nor the creator, the event is deleted, the stage has not started or is over, the judge is not assigned to the exercise, or the competitor already has a red card in the event |
| 500 | The dog is missing or does not exist |

**Reads:** [the whole competition](#what-scores-and-cards-share). It writes one row.
**Also:** empties the cached classification of the event. There, the competitor keeps their points but goes after the ones
without a red card, and earns no [ranking score](../obdx-competitor-event-score.md). They have nothing left to be scored,
so the event can become finished.

---

## GET /secured/events/{eventId}/{competitorId}/yellow-cards

Lists the yellow cards of a competitor in an event.

**Who:** any signed-in user.
**Code:** `GetObdxYellowCards` → `GetObdxYellowCardsServiceCase`

**Use case**
1. Reads the scores of the competitor in the event, and keeps the ones with a yellow card.

**Receives:** `eventId` and `competitorId`, in the path. `competitorId` is the identification of the dog.
**Answers:** 200 with a list of `exercise`, `judge` and `timestamp`, the time of the card. It has no particular order. It is
empty if there are no cards, and also if the event or the competitor does not exist.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** the scores of one competitor in one event. Not cached.
**Also:** nothing.

---

## GET /secured/events/{eventId}/{competitorId}/red-card

The red card of a competitor in an event, if they have one.

**Who:** any signed-in user.
**Code:** `GetObdxRedCard` → `GetObdxRedCardServiceCase`

**Use case**
1. Reads the red card of the competitor in the event. It is the same whether a judge gave it or it came from a second
   yellow card.

**Receives:** `eventId` and `competitorId`, in the path. `competitorId` is the identification of the dog.
**Answers:** 200 with `exercise`, `judge` and `timestamp`, the time of the card. If there is no card, 200 with no body. It is
the same if the event or the competitor does not exist.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** one row. Not cached.
**Also:** nothing.
