# Events

The events of a stage: creating and configuring them, enrolling dogs and downloading their documents. Today `OBDX`
(obedience) is the only discipline. Scoring an event is not on this page.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [POST /secured/events](#post-securedevents) | Create an event in a stage |
| [GET /secured/events/{id}](#get-securedeventsid) | Read an event with its whole configuration |
| [DELETE /secured/events/{id}](#delete-securedeventsid) | Delete an event |
| [PUT /secured/obdx/events/{id}](#put-securedobdxeventsid) | Configure an event: data, competitors, exercises and judges |
| [PUT /secured/events/{eventId}/enroll](#put-securedeventseventidenroll) | Enrol a dog in an event |
| [GET /secured/events/{eventId}/export](#get-securedeventseventidexport) | Download an event as a spreadsheet |
| [GET /secured/events/{eventId}/event-proof](#get-securedeventseventidevent-proof) | Download the proofs for the working booklets, as a PDF |

**Status of an event.** It is not stored: it is worked out each time from the dates of its stage and the scores. Days
are always UTC days. The first one that fits is the one it has:

| Status | When |
|---|---|
| `DELETED` | It was deleted |
| `FINISHED` | The last day of the stage has passed, or there are competitors and all of them are done: they have every score, are disqualified or do not compete |
| `STARTED` | It has a score |
| `CREATED` | Any other case |

The status of a stage, and what "the whole competition" means under "Reads", are in
[Competitions and stages](competitions.md).

---

## POST /secured/events

Creates an event in a stage, with only a name and a discipline. The rest is set later, by updating it.

**Who:** the organizer who created the stage.
**Code:** `CreateEvent` → `CreateEventServiceCase` → `CompetitionAggregate.createEvent`

**Use case**
1. Checks that the user is an organizer.
2. Finds the stage, and checks that it exists, that it is not deleted and that the user created it, in that order.
3. Checks that the stage is `CREATED`.
4. Checks that the discipline exists. Upper and lower case are the same.
5. Saves the event, with the user as its creator.

**Receives:** `id`, made up by the caller, `name`, `stageId` and `disciplineId`.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage |
| 404 | The stage does not exist, or `stageId` is missing |
| 409 | The discipline is missing or does not exist |
| 412 | The stage is deleted, or it is not `CREATED` |
| 500 | The body, the id or the name is missing, the id is already in use, even by a deleted event, or a value is too long (255) |

**Reads:** the whole competition.
**Also:** nobody can enrol yet, because the event has no deadline until it is updated.

---

## GET /secured/events/{id}

Reads an event with everything its organizer configured: competitors, exercises, judges and rules.

**Who:** the organizer who created the stage of the event.
**Code:** `GetEvent` → `GetEventServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Finds the event, and checks that it exists, that its stage is not deleted and that the user created that stage, in
   that order.
3. Works out its status, and looks up the names of its configuration and exercises in the files of the federations.

A deleted event is still returned, with the status `DELETED`, as long as its stage is not deleted.

**Receives:** the `id`, in the path. The parameter `ids` of the contract is ignored.
**Answers:** 200 with everything inside `obdx`. It has no scores.
- `status` of a competitor is `NOT_COMPETING`, `ENROLLED` if it was accepted, or `PENDING_ENROLL_ACCEPT` if not yet.
- Handler, team and country of a competitor are the ones its dog had when it joined the event or, if they were not
  kept, the ones it has now. Its name, breed, origin and owner are always the current ones.
- Competitors go by starting order, and exercises by position.
- Deleted judges are left out, both of the event and of its exercises.
- `configuration` and the names of the exercises are empty if the event is not configured yet. They are also empty if
  it uses an old version of the rules: only the newest version of each class is looked up.
- `extraction` says where the results came from. It is empty unless the competition was imported. If the source does
  not allow its results to be published again, it does not say which source it is.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage |
| 404 | The event does not exist |
| 412 | The stage of the event is deleted |

**Reads:** the whole competition, even though it answers about one event. The files of the federations are in memory.
**Also:** nothing.

---

## DELETE /secured/events/{id}

Deletes an event. The row stays in the database, marked as deleted, and no endpoint can bring it back.

**Who:** the organizer who created the stage of the event.
**Code:** `RemoveEvent` → `DeleteEventServiceCase` → `CompetitionAggregate.deleteEvent`

**Use case**
1. Checks that the user is an organizer.
2. Finds the event, and checks that it exists and that it is not deleted already.
3. Checks that the event is `CREATED`.
4. Checks that the user created the stage.
5. Marks it as deleted.

It can be deleted with dogs enrolled, and once the stage has begun, as long as it has no scores.

**Receives:** only the `id`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage |
| 404 | The event does not exist |
| 412 | The event is already deleted, or it is not `CREATED` |

**Reads:** the whole competition.
**Also:**
- Empties the cached classification of the event.
- Those enrolled are not told.
- The messages sent only to this event are no longer listed with the stage.
- The stage can no longer finish early, when all its events finish: it waits until its last day passes.

---

## PUT /secured/obdx/events/{id}

Configures an obedience event: its data, competitors, exercises and judges. It replaces everything at once.

**Who:** the organizer who created the event.
**Code:** `UpdateObdxEventInfo` → `UpdateObdxEventServiceCase` → `CompetitionAggregate.updateObdxEventInfo`

**Use case**
1. Checks that the user is an organizer.
2. Checks that there is a configuration, that there is a category and that the configuration allows it. The world
   championship categories (`WC_Q`, `WC_SEMI` and `WC_FINAL`) are only for grade 3 of the FCI. A configuration that has
   no rank allows any category.
3. Checks that no judge, exercise or dog is repeated, in that order.
4. Checks that every exercise has judges, and that they are among the judges of the event.
5. Checks that there are at least four judges if the average is `MID_AVG`, which leaves out the highest and the lowest
   score.
6. Checks that the event exists.
7. Checks that every collector, the person who writes down the scores of a judge, is a user of the app.
8. Checks that the dogs marked as in heat (`bih`) are female.
9. Checks that the event is not deleted, that the user created it and that it is `CREATED`, in that order.
10. Checks that the enrolment closes before the first day of the stage, and that there is no more than one main judge.
11. Works out the rank score of the event, from its configuration, its category and how many competitors it has: fewer
    than 10, from 10 to 24, or 25 or more. All of them count, also reserves and those not accepted yet.
12. Saves everything.

What happens to each competitor:
- One that was already in keeps the handler, country and team it joined with, and whether it competes. If `accepted` is
  missing, it also keeps whether it was accepted.
- A new one takes the handler, country and team that its dog has now. If `accepted` is missing, it is accepted.
- One that is not in the list is taken out. That includes a dog that enrolled after the caller read the event.

It does not check whether the configuration, the exercises or the awards exist, or whether two competitors have the
same number or position.

**Receives:** `name`, `configurationId`, `category`, `scoreCalculation` (`AVG` or `MID_AVG`), `enrollmentDeadline`,
`commissioner`, `awards`, `competitors`, `exercises` and `judges`.
- A list that is missing is an empty list, so it takes out what there was.
- `enrollmentDeadline` counts until the end of that day, in UTC. Without it, nobody can enrol.
- `position` is required in competitors and exercises. The `name` of an exercise is ignored.
- `bih`, `reserve` and `mainJudge` are false if missing.

**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the event |
| 404 | The event does not exist, a collector is not a user, or an exercise has a judge that is not among the event's |
| 412 | The configuration or the category is missing, or they do not go together |
| 412 | A judge, an exercise or a dog is repeated, an exercise has no judges, there are fewer than four judges with `MID_AVG`, or there is more than one main judge |
| 412 | A dog marked as in heat is not a female |
| 412 | The event is deleted or is not `CREATED`, or its enrolment would close on the first day of the stage or later |
| 500 | The body, the name or a position is missing, or `scoreCalculation` is missing |
| 500 | `scoreCalculation` or `category` is not one of the known values |
| 500 | A judge or a dog does not exist, or a value is too long (255, and 50 for `configurationId`, tags and awards) |

An unknown `scoreCalculation` or `category` fails before anything else, even before checking that the user is an
organizer.

**Reads:** the whole competition, and one query for each competitor and for each different collector.
**Also:**
- Creates an empty score for each competitor, exercise and judge that did not have one, and deletes the ones of the
  competitors, exercises and judges that are gone, with their cards.
- Empties the cached classification of the event.
- Nobody is told: not the dogs accepted, not the ones taken out.

---

## PUT /secured/events/{eventId}/enroll

Enrols a dog in an event.

**Who:** any signed-in user.
**Code:** `EnrollEvent` → `EnrollEventServiceCase` → `CompetitionAggregate.enrollDog`

**Use case**
1. Checks that the event exists.
2. If the dog is marked as in heat (`bih`), checks that it is a female.
3. Checks that the event is not deleted, that the last day of the stage has not passed, that enrolment is open and that
   the dog is not already in, in that order. Enrolment is open until the end of the deadline of the event, in UTC, and
   never while the stage is `TO_START` or `STARTED`. An event without a deadline is never open.
4. Adds the dog at the end of the starting order, waiting to be accepted by the organizer. It keeps the handler,
   country and team that the dog has at that moment.
5. Tells the creator of the event, unless they are the one enrolling.

**Receives:** `dogIdentification`, `bih` (false if missing) and `primer`, the number of its vaccination booklet, which
is optional. The `eventId` of the body is ignored: the one in the path counts.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The event does not exist |
| 412 | The event is deleted, the stage is over, enrolment is closed, the dog is already enrolled, or it is marked as in heat and is not a female |
| 500 | The dog does not exist, or `primer` is too long (255) |

**Reads:** the dog and the whole competition.
**Also:**
- Empties the cached classification of the event.
- Leaves a notification in the inbox of the creator of the event, and sends it to their devices if they have
  notifications on. The answer does not wait for it, and if it fails the dog is still enrolled.
- The rank score of the event does not change until the organizer updates the event, even though it depends on how many
  competitors there are.

---

## GET /secured/events/{eventId}/export

Downloads an event as an Excel file.

**Who:** the organizer who created the stage of the event.
**Code:** `ExportEvent` → `GetEventServiceCase`, `GetEventClassificationServiceCase` → `EventWorkbookWriter`

**Use case**
1. Reads the event, with the same checks as [GET /secured/events/{id}](#get-securedeventsid).
2. With `include_classification=true`, reads its classification too. If the competition was imported from a source that
   does not allow its results to be published again, it takes out the scores and the qualifications.
3. Writes the file, in the language of the request.

**Receives:** `include_classification` (false if missing).
**Answers:** 200 with an `.xlsx` file, named after the event. It has these sheets:
- Configuration, judges with the email of their collector, exercises and competitors.
- With the classification, one more with the results, and one for each competitor with the score of each judge in each
  exercise. If nobody is in the classification, these are left out.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage |
| 404 | The event does not exist or, with the classification, it is not configured yet or its configuration does not exist |
| 412 | The stage is deleted or, with the classification, the event is deleted, or it uses `MID_AVG` and has fewer than four judges left |

**Reads:** the whole competition. With the classification, also what the public classification reads, with the same
30-second cache. If the event is over and its classification is already stored, it is not worked out again.
**Also:** nothing.

---

## GET /secured/events/{eventId}/event-proof

Downloads a PDF with one strip for each competitor, to cut out and glue into the paper booklet where a dog's results
are written down.

**Who:** the organizer who created the stage of the event.
**Code:** `EventProof` → `GetEventServiceCase` → `ObdxEventProofRenderer`

**Use case**
1. Reads the event, with the same checks as [GET /secured/events/{id}](#get-securedeventsid).
2. Checks that its discipline has a proof. `OBDX` does.
3. Reads the classification of the event. If the competition was imported from a source that does not allow its results
   to be published again, it takes out the scores and the qualifications.
4. Checks that there is somebody in the classification.
5. Writes the strips, by competitor number, in the language of the request.

It can be downloaded at any time, also before the event finishes: the strips have the results of that moment.

**Receives:** only the `eventId`, in the path.
**Answers:** 200 with a PDF, named after the event. The pages are A4, in landscape, with as many strips as fit in each
one. A strip measures 20.5 x 6 cm, or is taller if there are too many judges, so it has to be printed at 100%. It has:
- The first day of the stage, the name of the organizer and the address of the competition.
- The class, the score, the qualification and the commissioner.
- The judges, with room to sign and the main one first. If none is marked as the main one, the first one takes that
  place.
- The position, the handler and the name of the dog.

Those disqualified and those not competing have a strip too.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the stage |
| 404 | The event does not exist, it is not configured yet, its configuration does not exist, or nobody is in its classification |
| 412 | The stage or the event is deleted, or the event uses `MID_AVG` and has fewer than four judges left |

A competitor is in the classification once the event has exercises with judges, or if it has a final score. So an event
with dogs enrolled but no exercises answers 404.

**Reads:** the whole competition, and what the public classification reads, with the same 30-second cache. If the event
is over and its classification is already stored, it is not worked out again.
**Also:** nothing.
