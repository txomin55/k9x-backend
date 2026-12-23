# Reference data

The lists that other requests take their values from (breeds, countries, configurations, awards and categories), how the
scores are worked out, and which trials have been imported.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /secured/breeds](#get-securedbreeds) | List the breeds |
| [GET /secured/countries](#get-securedcountries) | List the countries |
| [GET /countries](#get-countries) | The same list, without signing in |
| [GET /secured/disciplines/{id}/configurations](#get-secureddisciplinesidconfigurations) | The classes of each federation, with their exercises |
| [GET /secured/discipline/{id}/awards](#get-secureddisciplineidawards) | The awards an event can have |
| [GET /secured/discipline/{id}/categories](#get-secureddisciplineidcategories) | The categories an event can have |
| [GET /obdx/methodology](#get-obdxmethodology) | How the points of an obedience event are worked out |
| [GET /k9x/methodology](#get-k9xmethodology) | How the K9X index is worked out |
| [GET /extractions](#get-extractions) | The trials that were imported, by day |

Only the last one reads the database. The rest answer from the code and from files that come with it, so what they
answer changes only when a new version is deployed.

The only discipline is `OBDX` (obedience), in upper case. The names are in the language of the `Accept-Language` header,
unless the section says otherwise. If one has no translation, its id is sent instead.

---

## GET /secured/breeds

Lists the breeds that a dog can have.

**Who:** any signed-in user.
**Code:** `FetchBreeds` → `GetBreedListServiceCase`

**Use case**
1. Takes all the breeds, translates them and sorts them by name, in the alphabetical order of that language.

**Receives:** nothing.
**Answers:** 200 with a list of `id` and `name`.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing.
**Also:** nothing.

---

## GET /secured/countries

Lists the countries.

**Who:** any signed-in user.
**Code:** `FetchCountries` → `GetCountryListServiceCase`

**Use case**
1. Takes all the countries, translates them and sorts them by name, in the alphabetical order of that language.

**Receives:** nothing.
**Answers:** 200 with a list of `id`, the code of the country, and `name`.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing.
**Also:** nothing.

---

## GET /countries

The same list as [GET /secured/countries](#get-securedcountries), for visitors.

**Who:** anyone.
**Code:** `FetchPublicCountries` → `GetCountryListServiceCase`

**Use case**
1. The same as in `GET /secured/countries`.

**Receives:** nothing.
**Answers:** 200 with a list of `id`, the code of the country, and `name`.

It has no errors of its own.

**Reads:** nothing.
**Also:** nothing.

---

## GET /secured/disciplines/{id}/configurations

The classes that an event of the discipline can have, by federation, with the exercises of each one.

**Who:** organizers.
**Code:** `GetFederationsConfigurations` → `GetDisciplineFederationsConfigurationsServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Checks that the discipline exists.
3. Takes the classes of each federation. If a class has several versions, only the newest one is sent. The older ones
   are still used by the events that have them.

**Receives:** only the `id` of the discipline, in the path.
**Answers:** 200 with a list of federations under `obdx`. Each one has its `id` and `name`, and its classes, with the
`id` and `name` of the class and of each exercise. The `id` of a class includes its version.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |
| 404 | The discipline does not exist |

**Reads:** nothing. The files with the classes are loaded in memory when the backend starts.
**Also:** nothing.

---

## GET /secured/discipline/{id}/awards

The awards that an event of the discipline can have.

**Who:** any signed-in user.
**Code:** `FetchDisciplineAwards` → `GetAwardListServiceCase`

**Use case**
1. Checks that the discipline exists.
2. Takes its awards. For `OBDX` they are `CACOB` and `CACIOB`.

**Receives:** only the `id` of the discipline, in the path. The path says `discipline`, not `disciplines`.
**Answers:** 200 with a list of `id` and `name`. The name is not translated: it is the id with only its first letter in
upper case.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The discipline does not exist |

**Reads:** nothing.
**Also:** nothing.

---

## GET /secured/discipline/{id}/categories

The categories that an event of the discipline can have. The category counts when the points of the event are worked
out.

**Who:** any signed-in user.
**Code:** `FetchDisciplineCategories` → `GetEventCategoryListServiceCase`

**Use case**
1. Checks that the discipline exists.
2. Takes its categories, always in the same order. For `OBDX` they are `CLUB`, `OPEN`, `WC_Q`, `WC_SEMI` and `WC_FINAL`.
   The last three are the rounds of a world championship.

**Receives:** only the `id` of the discipline, in the path. The path says `discipline`, not `disciplines`.
**Answers:** 200 with a list of `id` and `name`. It does not say which classes allow each category.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | The discipline does not exist |

**Reads:** nothing.
**Also:** nothing.

---

## GET /obdx/methodology

The numbers behind the points of an obedience event, taken from the same rules that calculate them.

**Who:** anyone.
**Code:** `FetchObdxMethodology` → `GetObdxMethodologyServiceCase` → `ObdxConfigurationsRankThresholds`, `ObdxRank` and `ObdxCompetitorEventScore`

**Use case**
1. Takes the scale from 0 to 1000 and its letters, from E to S.
2. Takes the sizes of event, by number of competitors, and the categories.
3. For each federation, FCI first, takes the classes that have a place in the scale. For each class and category, works
   out the points of the event for each size.
4. Works out an example of the points a dog gets for its score: the final of a world championship, in the grade 3 of the
   FCI.

**Receives:** nothing.
**Answers:** 200 with `schemaVersion`, `globalScale`, `tiers`, `categories`, `federations` and `meritCurve`. The names
of categories and classes come in Spanish and in English, whatever the `Accept-Language` header says. The
federations come with their official name, and the qualifications with their English one.

It has no errors of its own.

**Reads:** nothing. It is calculated in each request, but the answer says that anyone can keep it for a day
(`Cache-Control: max-age=86400, public`).
**Also:** nothing. After a deploy that changes the rules, the old answer can still be seen for up to a day.

---

## GET /k9x/methodology

The numbers behind the K9X index of a dog, taken from the same rules that calculate it.

**Who:** anyone.
**Code:** `FetchK9xMethodology` → `GetK9xMethodologyServiceCase` → `DogRankIndex`

**Use case**
1. Takes the scale from 0 to 1000.
2. Takes the two curves that make the index go down: how much each result counts as it gets older, and how much the
   whole index counts as time passes since the last result.
3. Works out the index in some examples: with one, two and three results, with a single weak result, and over 60 months
   for four made-up dogs.

**Receives:** nothing.
**Answers:** 200 with `schemaVersion`, `indexScale`, `decayCurves` and `indexExample`. The names of the made-up dogs
come in Spanish and in English, whatever the `Accept-Language` header says.

It has no errors of its own.

**Reads:** nothing. It is calculated in each request, but the answer says that anyone can keep it for a day
(`Cache-Control: max-age=86400, public`).
**Also:** nothing. After a deploy that changes the rules, the old answer can still be seen for up to a day.

---

## GET /extractions

The trials that were imported from other sources, by the day they were loaded.

**Who:** anyone.
**Code:** `FetchExtractionLog` → `GetExtractionLogServiceCase`

**Use case**
1. Reads the stages of the imported competitions, with their events. What is deleted does not count.
2. Groups them by the day, in UTC, of the latest import of their competition. A competition that is imported again moves
   to the new day, and is no longer in the old one.
3. Sorts the days, the newest first, and the stages of each day, the ones that start later first.

**Receives:** nothing.
**Answers:** 200 with a list of days, each with its stages, and each stage with its events. The country is only its
code, without a name. For each event:
- `competitorCount` counts everyone enrolled, whether they competed or not.
- `rank` is the letter of the event, from E to S. It is empty if the event has no points.

With no imports, the list is empty.

It has no errors of its own.

**Reads:** every imported stage and every event in them, in two queries and with no pages. It is kept in memory for an
hour, the same for everyone.
**Also:** nothing. Turning maintenance off empties that memory, so after an import the new trials show at once.
