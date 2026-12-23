# Competitions and stages

A competition has stages, each with its dates, and a stage has events. A stage is what other pages also call a trial.
The events have [their own page](events.md).

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /secured/competitions](#get-securedcompetitions) | List the user's competitions |
| [POST /secured/competitions](#post-securedcompetitions) | Create a competition |
| [GET /secured/competitions/selectable](#get-securedcompetitionsselectable) | List the names of everyone's competitions, stages and events |
| [PUT /secured/competitions/{id}](#put-securedcompetitionsid) | Change the data of a competition |
| [DELETE /secured/competitions/{id}](#delete-securedcompetitionsid) | Delete a competition, with its stages and events |
| [POST /secured/stages](#post-securedstages) | Add a stage to a competition |
| [PUT /secured/stages/{id}](#put-securedstagesid) | Change the name and dates of a stage |
| [DELETE /secured/stages/{id}](#delete-securedstagesid) | Delete a stage, with its events |
| [POST /secured/stages/{id}/notifications](#post-securedstagesidnotifications) | Send a message to those who follow or take part in events |

**Statuses.** They are not stored: they are worked out each time from the dates and the scores. Days are always UTC
days.

| Status | A stage | A competition |
|---|---|---|
| `CREATED` | Its first day has not come | Any other case, also when it has no stages |
| `TO_START` | Its first day has come, and no event has a score | - |
| `STARTED` | An event has a score | Any of its stages is `TO_START` or `STARTED` |
| `FINISHED` | Its last day has passed, or all its events are finished | All its stages are finished |

- When several fit a stage, `FINISHED` wins, and then `STARTED`. The status of an event is in [its page](events.md).
- A competition with a finished stage and another one that has not come yet is `CREATED`.
- Deleted stages do not count for the competition. A deleted event does count for its stage: it is never finished, so
  the stage only finishes when its last day passes.

**The whole competition**, under "Reads", is the competition with all its stages and events, deleted ones included, and
the competitors, exercises, judges and scores of each event. It is read by its id, with a fixed number of queries, and
it is not cached.

---

## GET /secured/competitions

Lists the competitions that the user created, with their stages, events and messages.

**Who:** organizers.
**Code:** `FetchCompetitions` → `GetCompetitionListServiceCase` → `CompetitionLifecycle`

**Use case**
1. Checks that the user is an organizer.
2. Reads the competitions that the user created and are not deleted. With `country`, only the ones of that country.
3. Reads the messages sent to the events of their stages.
4. Orders the competitions by their nearest stage: first the ones with a stage that starts today or later, the soonest
   first; then the ones whose stages have all started before today, the most recent first; and last, the ones without
   stages.
5. Works out the status of each competition, stage and event.

**Receives:** `country`, compared exactly as it is stored. A blank one is ignored.
**Answers:** 200 with a list. Deleted stages and events are left out.
- Stages go by their first day, and events by when they were created.
- `rank` is the letter of the event, from E to S. It is empty until the event is configured.
- `notifications` are the messages of the stage, the newest first.
- `extraction` says where the results came from. It is empty unless the competition was imported. If the source does
  not allow its results to be published again, it does not say which source it is.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |

**Reads:** the user's competitions with their stages, events, messages and origin, with no pages. Competitors and
scores are only counted in the database, except for the events that have competitors and whose stage is not past its
last day: those are read in full, to know whether everybody has finished. Not cached.
**Also:** nothing.

---

## POST /secured/competitions

Creates a competition, with only a name. The user becomes its creator, the only one who can change it.

**Who:** organizers.
**Code:** `CreateCompetition` → `CreateCompetitionServiceCase` → `CompetitionAggregate.createNew`

**Use case**
1. Checks that the user is an organizer.
2. Saves the competition, with the user as its creator and an empty country.

It does not check whether there is already a competition with the same name.

**Receives:** `id`, made up by the caller, and `name`.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |
| 500 | The body, the id or the name is missing, the id is already in use, even by a deleted competition, or a value is too long (255) |

**Reads:** nothing. It writes one row.
**Also:** nothing.

---

## GET /secured/competitions/selectable

Lists the id and name of every competition, whoever created it, with its stages and events. It is meant for choosing
events, for example for a ranking.

**Who:** organizers.
**Code:** `FetchSelectableCompetitions` → `GetSelectableCompetitionListServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Reads all the competitions, stages and events that are not deleted.

**Receives:** nothing.
**Answers:** 200 with a list of competitions by name, each with its stages by first day, and each stage with its events
by name. Only ids and names. A competition without stages, or a stage without events, is also listed, with an empty
list.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |

**Reads:** the id and name of every competition, stage and event not deleted, in one query, with no filter and no
pages. Not cached.
**Also:** nothing.

---

## PUT /secured/competitions/{id}

Changes the name, description, country and address of a competition.

**Who:** the organizer who created the competition.
**Code:** `UpdateCompetition` → `UpdateCompetitionServiceCase` → `CompetitionAggregate.update`

**Use case**
1. Checks that the user is an organizer.
2. If there is an address, asks OpenStreetMap (its Nominatim service) for its coordinates. If it does not find it or
   does not answer well, it goes on without coordinates.
3. Finds the competition, and checks that it exists, that it is not deleted and that the user created it, in that
   order.
4. Checks that the competition is `CREATED`.
5. Saves the data and the coordinates.

It does not check whether the country exists.

**Receives:** `name`, `description`, `country` and `address`. All of them are replaced: what is missing is left empty,
except the name, which is required. The coordinates are replaced too.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the competition |
| 404 | The competition does not exist |
| 412 | The competition is deleted, or it is not `CREATED` |
| 500 | The body or the name is missing, or a value is too long (255, and 50 for `country`) |

**Reads:** the whole competition.
**Also:** the classification of its events can show the old name for up to 30 seconds, because its cache is not
emptied.

---

## DELETE /secured/competitions/{id}

Deletes a competition, with its stages and events. The rows stay in the database, marked as deleted, and no endpoint
can bring them back.

**Who:** the organizer who created the competition.
**Code:** `RemoveCompetition` → `DeleteCompetitionServiceCase` → `CompetitionAggregate.delete`

**Use case**
1. Checks that the user is an organizer.
2. Finds the competition, and checks that it exists, that it is not deleted already and that the user created it, in
   that order.
3. Checks that all its stages are `CREATED`. A competition without stages can always be deleted. The ones that the
   support account creates for the automatic tests, whose name starts with `--SMOKE--`, skip this check.
4. Marks as deleted the competition, its stages and their events.

**Receives:** only the `id`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the competition |
| 404 | The competition does not exist |
| 412 | The competition is already deleted, or one of its stages is not `CREATED` |

**Reads:** the whole competition.
**Also:** empties the cached classification of its events. Nobody is told, not even those enrolled in them.

---

## POST /secured/stages

Adds a stage to a competition.

**Who:** the organizer who created the competition.
**Code:** `CreateStage` → `CreateStageServiceCase` → `CompetitionAggregate.createStage`

**Use case**
1. Checks that the user is an organizer.
2. Finds the competition, and checks that it exists, that it is not deleted and that the user created it, in that
   order.
3. Checks that the competition is `CREATED`.
4. Checks that the last day is not before the first one.
5. Saves the stage, with the user as its creator. It goes from the start of the first day to the end of the last one,
   in UTC, whatever the time in the request.

The dates can be in the past. The stage is then `TO_START` or `FINISHED` from the beginning, and it can no longer be
changed or deleted.

**Receives:** `id`, made up by the caller, `name`, `competitionId`, and `dateFrom` and `dateTo`, in milliseconds.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the competition |
| 404 | The competition does not exist, or `competitionId` is missing |
| 412 | The competition is deleted or is not `CREATED`, or the last day is before the first one |
| 500 | The body, the id, the name or a date is missing, the id is already in use, even by a deleted stage, or a value is too long (255) |

**Reads:** the whole competition.
**Also:** the status of the competition can change, because it depends on its stages.

---

## PUT /secured/stages/{id}

Changes the name and the dates of a stage.

**Who:** the organizer who created the stage and its competition.
**Code:** `UpdateStage` → `UpdateStageServiceCase` → `CompetitionAggregate.updateStage`

**Use case**
1. Checks that the user is an organizer.
2. Finds the stage, and checks that it exists, that it is not deleted and that the user created it, in that order.
   Then, that the user also created the competition.
3. Checks that the stage is `CREATED`.
4. Checks that the last day is not before the first one.
5. Checks that the enrolment of every event that is not deleted still closes before the new first day.
6. Saves the name and the dates, as whole UTC days, like when creating it.

**Receives:** `name`, and `dateFrom` and `dateTo`, in milliseconds. The three are required.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage or its competition |
| 404 | The stage does not exist |
| 412 | The stage is deleted or is not `CREATED`, the last day is before the first one, or an event would close its enrolment on the new first day or later |
| 500 | The body, the name or a date is missing, or the name is too long (255) |

**Reads:** the whole competition.
**Also:** the classification of its events can show the old name for up to 30 seconds, because its cache is not
emptied. Those enrolled are not told about the new dates.

---

## DELETE /secured/stages/{id}

Deletes a stage, with its events. The rows stay in the database, marked as deleted, and no endpoint can bring them
back.

**Who:** the organizer who created the stage and its competition.
**Code:** `RemoveStage` → `DeleteStageServiceCase` → `CompetitionAggregate.deleteStage`

**Use case**
1. Checks that the user is an organizer.
2. Finds the stage, and checks that it exists, that it is not deleted already and that the user created it, in that
   order. Then, that the user also created the competition.
3. Checks that the stage is `CREATED`.
4. Marks as deleted the stage and its events.

**Receives:** only the `id`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage or its competition |
| 404 | The stage does not exist |
| 412 | The stage is already deleted, or it is not `CREATED` |

**Reads:** the whole competition.
**Also:** empties the cached classification of its events. Nobody is told, not even those enrolled in them.

---

## POST /secured/stages/{id}/notifications

Sends one or more messages to the people in some events of a stage: the owners of the enrolled dogs, and the users
subscribed to those events.

**Who:** the organizer who created the events.
**Code:** `CreateStageNotifications` → `CreateStageNotificationsServiceCase` → `CompetitionAggregate.assertEventNotifiableBy`

**Use case**
1. Checks that the user is an organizer. If the list is empty, it ends here with a 200.
2. Finds the stage, and checks that it exists, that it is not deleted and that it is not finished, in that order.
3. Checks that every message has at least one event.
4. Checks each event: that it exists in this competition, that it is not deleted, that it is of this stage, that the
   user created it and that it is not finished, in that order.
5. Saves each message, linked to its events.
6. Leaves a notification in the inbox of everybody it is for, except the one who sends it. Each person gets a message
   once, even with several dogs or events in it. Dogs waiting to be accepted, reserves and those not competing count
   too.
7. Sends it to the devices of those people.

Everything is checked before anything is saved, and it is all saved or nothing is. The sending to the devices starts
once it is saved, so if that fails the notification is still in the inbox.

**Receives:** a list of messages, each with `eventIds` and `content`.
**Answers:** 200 with no content. It does not wait for the devices.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created one of the events |
| 404 | The stage does not exist, or one of the events is not in its competition |
| 412 | The stage is deleted or finished, a message has no events, or an event is deleted, finished or of another stage |
| 500 | A message has no `content` or repeats an event, or the owner of an enrolled dog is not a user of the app |

**Reads:** the whole competition and, for each message, the people it is for. Then, for each person, their devices.
**Also:** the messages are listed with the stage, in `GET /secured/competitions` and in the public endpoints, as long
as one of their events is not deleted. Somebody who turned notifications off gets the message only in their inbox. A
device that no longer exists is forgotten.
