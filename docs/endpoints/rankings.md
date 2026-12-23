# Rankings

A ranking puts together the results of several events. Organizers create them, and anyone can see their results. The last
endpoint is a different thing: the K9X ranking, which places every dog by its K9X index.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [POST /secured/rankings](#post-securedrankings) | Create a ranking, or replace it |
| [GET /secured/rankings](#get-securedrankings) | List the user's rankings |
| [GET /secured/rankings/group-bys](#get-securedrankingsgroup-bys) | The ways to group the competitors |
| [GET /secured/rankings/include-bys](#get-securedrankingsinclude-bys) | The ways to choose which results count |
| [GET /secured/rankings/{id}](#get-securedrankingsid) | The configuration of a ranking |
| [DELETE /secured/rankings/{id}](#delete-securedrankingsid) | Delete a ranking |
| [GET /rankings/{id}](#get-rankingsid) | The results of a ranking |
| [GET /k9x/ranking](#get-k9xranking) | How the dogs are spread over the K9X index |

## What a ranking is

| Field | What it says |
|---|---|
| `eventIds` | The events it puts together |
| `groupBy` | What is ranked: each dog (`INDIVIDUAL`), each `TEAM` or each `COUNTRY` |
| `includeBy` | Which results of each group count: the best ones (`HIGHEST`), the worst ones (`LOWEST`) or `ALL` |
| `includedCount` | How many of them count. It is empty with `ALL` |
| `includeReserves` | Whether the competitors entered as reserves count |

Only the configuration is stored. The results are worked out in each request, so they follow the classification of the
events.

A ranking whose id starts with `ranking_competition` belongs to a competition. It works like the others, except that it is
not in the user's list, and that its id is given to visitors in
[the rankings of an event](trials.md#get-stagesideventseventidrankings).

---

## POST /secured/rankings

Creates a ranking. If the user already has one with that id, it is replaced whole: there is no other way to change it.

**Who:** organizers. Only the creator of a ranking can replace it.
**Code:** `CreateRanking` → `SaveRankingServiceCase` → `RankingGuards`

**Use case**
1. Checks that `groupBy` and `includeBy` are among the known values, in upper or lower case.
2. Checks that the user is an organizer.
3. Checks that there is at least one event and that none is repeated. Unless `includeBy` is `ALL`, also that
   `includedCount` is 1 or more.
4. Checks that all the events exist and are not deleted.
5. If there is already a ranking with that id, checks that the user created it, and deletes it.
6. Saves the ranking, with the user as its creator and the current time.

The events can be from any organizer, and it does not matter whether they have results yet.

**Receives:** `rankingId`, made up by the caller, `name` and the fields [above](#what-a-ranking-is). `includeReserves` is
true if missing. With `ALL`, `includedCount` is ignored.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the ranking with that id |
| 412 | `groupBy` or `includeBy` is missing or unknown, there are no events, one is repeated, does not exist or is deleted, or `includedCount` is needed and is missing or less than 1 |
| 500 | The id or the name is missing, or is longer than 255 |

**Reads:** the ids of the events, and the ranking with that id. Not cached. It writes one row.
**Also:** nothing. The events and the competitors are not told.

---

## GET /secured/rankings

Lists the rankings that the user created.

**Who:** organizers.
**Code:** `FetchRankings` → `GetRankingListServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Reads the rankings the user created, the last one saved first. The ones that belong to a competition are left out.

**Receives:** nothing.
**Answers:** 200 with a list of rankings, without their events: only `eventCount`, which also counts the ones deleted since
then. With no rankings, the list is empty.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |

**Reads:** the user's rankings, in one query and with no pages. Not cached.
**Also:** nothing.

---

## GET /secured/rankings/group-bys

The values that `groupBy` can have.

**Who:** any signed-in user.
**Code:** `FetchRankingGroupBys` → `GetRankingGroupByListServiceCase` → `RankingGroupBy`

**Use case**
1. Lists the values, with their name in the language of the request.

**Receives:** nothing.
**Answers:** 200 with a list of `id` and `name`: `INDIVIDUAL`, `TEAM` and `COUNTRY`.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing. The values are in the code.
**Also:** nothing.

---

## GET /secured/rankings/include-bys

The values that `includeBy` can have.

**Who:** any signed-in user.
**Code:** `FetchRankingIncludeBys` → `GetRankingIncludeByListServiceCase` → `RankingIncludeBy`

**Use case**
1. Lists the values, with their name in the language of the request.

**Receives:** nothing.
**Answers:** 200 with a list of `id` and `name`: `HIGHEST`, `LOWEST` and `ALL`.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing. The values are in the code.
**Also:** nothing.

---

## GET /secured/rankings/{id}

The configuration of a ranking, not its results.

**Who:** the organizer who created the ranking.
**Code:** `FetchRanking` → `GetRankingServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Finds the ranking among the ones the user created, including the ones that belong to a competition.

**Receives:** only the `id`, in the path.
**Answers:** 200 with the ranking and its events, with their id and name. The events deleted since it was saved are left out.
If the ranking does not exist, or somebody else created it, **204** with no body.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |

**Reads:** one ranking and the names of its events, in one query. Not cached.
**Also:** nothing.

---

## DELETE /secured/rankings/{id}

Deletes a ranking. The row is removed from the database.

**Who:** the organizer who created the ranking.
**Code:** `RemoveRanking` → `DeleteRankingServiceCase` → `RankingGuards`

**Use case**
1. Checks that the user is an organizer.
2. Finds the ranking, and checks that it exists and that the user created it, in that order.
3. Deletes it.

**Receives:** only the `id`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else created the ranking |
| 404 | The ranking does not exist |

**Reads:** one ranking, by its id. Not cached.
**Also:** its results can no longer be seen, and it is no longer among the rankings of its events. The events and their
results do not change.

---

## GET /rankings/{id}

The results of a ranking: the groups in order, with the result of each of their dogs in each event.

**Who:** anyone who has the id.
**Code:** `FetchRankingClassification` → `GetRankingClassificationServiceCase` → `RankingAggregation.aggregate`

**Use case**
1. Finds the ranking.
2. Gets the classification of each event, exactly as
   [its own endpoint](trials.md#get-eventseventidclassification) does: from the snapshot, from the cache or calculated. An
   event whose classification gives a 404 or a 412 is left out, for example because it was deleted.
3. Leaves out the reserves, if the ranking does not include them.
4. Puts the dogs in groups. With `TEAM` and `COUNTRY`, a dog without a team or a country is left out. If it changed between
   events, the one of the last event of the ranking is used.
5. For each group, puts together all the results of all its dogs, and adds up the ones that count: the `includedCount` best or
   worst of the whole group, not of each dog. If there are fewer, all of them count.
6. Sorts the groups by total, the highest first. Groups with the same total share the position, and all of them have `tied`.

A result is the total of the dog in the event. A competitor who does not compete has none. One who is still waiting for
their first score has 0, and a disqualified one keeps their points.

**Receives:** only the `id`, in the path.
**Answers:** 200 with the events, in the order of the ranking, and the groups. Each dog has one cell for each event, with its
`score`, empty if it has no result there, and `counts`, which says if it was added to the total. In events with
[restricted results](trials.md#restricted-results), `score` is empty too, but the total still counts it. If the ranking does
not exist, **204** with no body.

There are no errors of its own.

**Reads:** the ranking and, for each of its events, what the classification of that event reads. The ranking is not cached;
the classifications are, [as always](trials.md#how-a-classification-is-kept).
**Also:** nothing.

---

## GET /k9x/ranking

How the dogs are spread over the K9X index and, if asked, where one of them is. How the index is calculated is in
[K9X_indice_nivel_spec.md](../K9X_indice_nivel_spec.md), in Spanish.

**Who:** anyone.
**Code:** `FetchK9xRanking` → `GetDogRankingServiceCase` → `DogRankDistribution`

**Use case**
1. Counts the dogs with each index, from 100 up. With `country`, only the ones of that country.
2. Puts them in bands of 20 points, from 100 to 1000. The last one includes 1000.
3. With `dog`, finds its position: one more than the number of dogs with a higher index. Dogs with the same index share it.

It reads a table that a job writes again whole on the 1st and the 16th of each month, at 02:00 UTC. So a new result is not
seen until then, and the country is the one that the dog had that day.

**Receives:** `country` and `dog`, the identification of a dog. Both are optional. `country` is compared exactly as it is
stored.
**Answers:** 200 with:
- `total`: the dogs counted.
- `asOf`: when the job wrote the table. It is empty if there are no dogs in it.
- `buckets`: all the bands, the lowest first, including the ones with no dogs.
- `highlight`: the dog asked for, with its `index`, `position` and `topPercent`, the percentage of the best dogs it is in,
  rounded up. It is empty if no dog was asked for, or if the dog has no index, is below 100, is deleted or is not of that
  country.

There are no errors of its own.

**Reads:** the number of dogs with each index, the date of the table and, with `dog`, one dog. The database does the
counting. Not cached.
**Also:** nothing.
