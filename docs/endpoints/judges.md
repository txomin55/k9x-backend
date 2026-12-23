# Judges

The judges that organizers register, to assign them later to their events. Assigning them is part of updating an event,
not of this page.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /secured/judges](#get-securedjudges) | List judges |
| [POST /secured/judges](#post-securedjudges) | Register a judge |
| [PUT /secured/judges/{id}](#put-securedjudgesid) | Change the name and country of a judge |
| [DELETE /secured/judges/{id}](#delete-securedjudgesid) | Delete a judge |

---

## GET /secured/judges

Lists the judges, either all of them or only the ones the user registered.

**Who:** organizers.
**Code:** `FetchJudges` → `GetJudgeListServiceCase`

**Use case**
1. Checks that the user is an organizer.
2. Reads the judges that are not deleted, by name and then by id. With `created=true`, only the ones the user registered.
   With `country`, only the ones of that country.
3. Takes out the anonymous judges, unless the user is the support account. They are the ones whose id is `UNKNOWN`, or
   `UNKNOWN_` and a number: the imports use them when a source does not say who judged.

**Receives:** `created` (false if missing) and `country`, compared exactly as it is stored. A blank `country` is
ignored.
**Answers:** 200 with a list of `id`, `name` and `country`. `country` is empty if the judge has none. With no judges, the
list is empty.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |

**Reads:** the judges that match, in one query and with no pages. Without `created` or `country`, that is every judge
not deleted. Not cached.
**Also:** nothing.

---

## POST /secured/judges

Registers a judge. The user becomes its creator, the only one who can change or delete it.

**Who:** organizers.
**Code:** `CreateJudge` → `CreateJudgeServiceCase` → `JudgeGuards`

**Use case**
1. Checks that the user is an organizer.
2. Checks that there is an id, and then that there is a name.
3. Saves the judge, with the user as its creator.

It does not check whether there is already a judge with the same name, or whether the country exists.

**Receives:** `id`, made up by the caller, `name` and `country`, which is optional.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer |
| 412 | The id or the name is missing or blank |
| 500 | The id is already in use, even by a deleted judge, or a value is too long (255 for `id` and `name`, 50 for `country`) |

**Reads:** nothing. It writes one row.
**Also:** nothing.

---

## PUT /secured/judges/{id}

Changes the name and the country of a judge.

**Who:** the organizer who registered the judge.
**Code:** `UpdateJudge` → `UpdateJudgeServiceCase` → `JudgeGuards`

**Use case**
1. Checks that the user is an organizer.
2. Checks that there is a name.
3. Finds the judge, and checks that it exists, that it is not deleted and that the user registered it, in that order.
4. Saves the name and the country.

**Receives:** `name` and `country`. Both are replaced: if `country` is missing, the judge is left without one.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else registered the judge |
| 404 | The judge does not exist |
| 412 | The name is missing or blank, or the judge is deleted |
| 500 | A value is too long (255 for `name`, 50 for `country`) |

**Reads:** one judge, by its id. Not cached.
**Also:** the events that have this judge show the new name, because they do not keep a copy of it. Their classification
is different:
- While it is still being calculated, it can show the old name for up to a minute, because its caches are not emptied.
- Once the trial is over, a daily job stores it for good, and it keeps the name of that day.

---

## DELETE /secured/judges/{id}

Deletes a judge. The row stays in the database, marked as deleted, and no endpoint can bring it back.

**Who:** the organizer who registered the judge.
**Code:** `RemoveJudge` → `DeleteJudgeServiceCase` → `JudgeGuards`

**Use case**
1. Checks that the user is an organizer.
2. Finds the judge, and checks that it exists, that it is not deleted already and that the user registered it, in that
   order.
3. Marks it as deleted.

**Receives:** only the `id`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, the user is not an organizer, or somebody else registered the judge |
| 404 | The judge does not exist |
| 412 | The judge is already deleted |

**Reads:** one judge, by its id. Not cached.
**Also:** the judge is no longer listed, and the events that have it stop showing it among their judges. Their
classification is different:
- While it is still being calculated, it can show the judge for up to a minute, because its caches are not emptied.
- Once the trial is over, a daily job stores it for good, and it keeps the judge if it was not deleted by then.
