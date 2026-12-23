# Dogs

The dogs that users and organizers register, and what anyone can see of a dog: its details, its trials and its K9X
index.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /secured/dogs](#get-secureddogs) | List the user's dogs or, for an organizer, all of them |
| [POST /secured/dogs](#post-secureddogs) | Register a dog |
| [PUT /secured/dogs/{identification}](#put-secureddogsidentification) | Change a dog |
| [DELETE /secured/dogs/{identification}](#delete-secureddogsidentification) | Delete a dog |
| [GET /dogs](#get-dogs) | The public list of dogs, by their K9X index |
| [GET /dogs/{identification}](#get-dogsidentification) | The public details of a dog |
| [GET /dogs/{identification}/participations](#get-dogsidentificationparticipations) | The events a dog has been in |
| [GET /dogs/{identification}/index](#get-dogsidentificationindex) | How the K9X index of a dog has changed |

## What these endpoints share

**The owner and the creator.** The owner is the email of a user, and may be missing. The creator is who registered the
dog. A dog can be changed or deleted only by:
- its owner, if it has one;
- its creator, if it has no owner and the creator is an organizer.

**Pages.** The lists take `page`, which starts at 0, and `size`, from 1 to 200. Without `size` they answer everything in
one page, and `page` is ignored. The answer has `items`, `page`, `size`, `total` and `totalPages`. With no dogs,
`totalPages` is 0.

**Text filters.** They look for the text anywhere, and upper or lower case does not matter, but accents do. `country` is
compared exactly as it is stored. A blank filter is ignored.

**Names.** `breed` and `country` are answered as an `id` and a `name`, in the language of the `Accept-Language` header.
If there is no translation, the name is the id.

---

## GET /secured/dogs

Lists dogs with all their data, by name and then by identification.

**Who:** any signed-in user. An organizer can list every dog; anyone else, only their own.
**Code:** `GetDogList` → `GetDogListServiceCase`

**Use case**
1. Decides whose dogs to list:
   - With `owned=true`, the ones the user owns.
   - With `created=true`, the ones the user registered, as long as nobody else owns them.
   - With both, the ones that meet either.
   - With neither, every dog for an organizer, and the same as with both for anyone else.
2. Reads the ones that are not deleted and match the filters. If both `name` and `identification` are sent, a dog needs
   to match only one of them.

**Receives:** `owned` and `created` (false if missing), `name`, `identification`, `country`, `page` and `size`.
**Answers:** 200 with a page of dogs. `owned` is true if the user is the owner, or if the dog has none and the user
registered it.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 500 | `page` is below 0, or `size` is not between 1 and 200 |

**Reads:** the dogs of the page and, with `size`, a count. Without `size`, every dog that matches: for an organizer with
no filters, that is all of them. Not cached.
**Also:** nothing.

---

## POST /secured/dogs

Registers a dog. The user becomes its creator.

**Who:** any signed-in user, for a dog of their own. An organizer can also register one for another owner, or without an
owner.
**Code:** `CreateDog` → `CreateDogServiceCase`

**Use case**
1. Unless the user is an organizer, checks that `owner` is their own email.
2. Checks that no other dog has that `identification`, and then that none has that `origin`. Deleted dogs do not count.
3. Saves the dog. The identification of a deleted dog can be used again.

It does not check whether the breed and the country exist.

**Receives:** `identification`, `name`, `breed`, `origin`, `country` and `team`, and optionally `image`, `license`,
`owner`, `handler`, `sex` (`MALE` or `FEMALE`), `withersCm` and `threeFciGenerationsConfirmed`.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user is not an organizer and `owner` is not their email |
| 409 | Another dog has the same identification or origin |
| 500 | One of the first six values is missing, `sex` is not one of the two, or a value is too long (50 for `breed`, `country`, `team` and `owner`, 255 for the other texts) |

**Reads:** two dogs at most, by their identification and by their origin. Not cached. It writes one row.
**Also:** nothing.

---

## PUT /secured/dogs/{identification}

Changes the data of a dog, all but its identification.

**Who:** its owner or, if it has none, the organizer who registered it.
**Code:** `UpdateDog` → `UpdateDogServiceCase` → `DogGuards`

**Use case**
1. Finds the dog, and checks that it exists and that the user can change it, in that order.
2. Checks that no other dog has that `origin`. A blank one is not checked.
3. Saves all the data.

**Receives:** the same as [POST /secured/dogs](#post-secureddogs), without `identification`. Everything is replaced: an
optional value that is missing is emptied. That includes `owner`, so without it the dog is left with no owner.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user cannot change this dog |
| 404 | The dog does not exist, or is deleted |
| 409 | Another dog has the same origin |
| 500 | `name`, `breed`, `origin`, `country` or `team` is missing, `sex` is not `MALE` or `FEMALE`, or a value is too long, with the same limits as when registering it |

**Reads:** two dogs at most, by their identification and by their origin. Not cached.
**Also:**
- If `owner` changes, only the new owner can change the dog from then on.
- The events that the dog is in show its new name and breed, but keep the handler, the country and the team it had when
  it entered. While a classification is still being calculated, it can show the old data for up to a minute. Once the
  trial is over, a daily job stores it for good, with the data of that day.
- A new country counts at once in `GET /dogs`, and in the K9X ranking when it is next calculated, on days 1 and 16 of
  each month.

---

## DELETE /secured/dogs/{identification}

Deletes a dog. The row stays in the database, marked as deleted, and its identification can be used again.

**Who:** its owner or, if it has none, the organizer who registered it.
**Code:** `RemoveDog` → `DeleteDogServiceCase` → `DogGuards`

**Use case**
1. Finds the dog, and checks that it exists and that the user can delete it, in that order.
2. Marks it as deleted.

It does not check whether the dog is enrolled in any event.

**Receives:** only the `identification`, in the path.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session, or the user cannot delete this dog |
| 404 | The dog does not exist, or is already deleted |

**Reads:** one dog, by its identification. Not cached.
**Also:**
- The dog is no longer listed, and its public pages answer 404.
- The events it is in keep it as a competitor, but without its name or breed, and it no longer appears when collecting
  their scores. Classifications already stored do not change.
- The K9X ranking counts it until it is next calculated, on days 1 and 16 of each month.

---

## GET /dogs

The public list of dogs, with the best K9X index first. The ones with no index go last. Dogs with the same index go by
name, and then by identification.

**Who:** anyone.
**Code:** `FetchAllDogs` → `GetPublicDogListServiceCase`

**Use case**
1. Reads the dogs that are not deleted and match all the filters, each with its latest index.
2. Works out the position of each one among all the dogs or, with `country`, among the ones of that country. `name` and
   `handler` do not change the positions.

**Receives:** `name`, `handler`, `country`, `page` and `size`.
**Answers:** 200 with a page of dogs. The ones that need explaining are:
- `rank`: the index as text, or `NO_K9X_INDEX_GENERATED` if the dog has none.
- `position`: empty if the dog has no index. Dogs with the same index share it, and the next one skips: 1, 2, 2, 4.
- `tied`: true if it shares its position.

| Error | When |
|---|---|
| 500 | `page` is below 0, or `size` is not between 1 and 200 |

**Reads:** the dogs of the page and, with `size`, a count. Without `size`, every dog that matches. To work out the
positions, the database goes through the whole history of indexes in each request. Not cached.
**Also:** nothing. The index is not calculated here: a job does it on days 1 and 16 of each month.

---

## GET /dogs/{identification}

The public details of a dog.

**Who:** anyone.
**Code:** `FetchDog` → `GetPublicDogServiceCase`

**Use case**
1. Finds the dog, and checks that it exists.

**Receives:** only the `identification`, in the path.
**Answers:** 200 with the data of the dog, its `owner` included if it has one, and the date of its last change. It does
not say who registered it, or when.

| Error | When |
|---|---|
| 404 | The dog does not exist, or is deleted |

**Reads:** one dog, by its identification. Not cached.
**Also:** nothing.

---

## GET /dogs/{identification}/participations

The events that a dog has been in, by year.

**Who:** anyone.
**Code:** `FetchDogParticipations` → `GetDogParticipationsServiceCase`

**Use case**
1. Checks that the dog exists.
2. Reads every event it is in, unless the event, its stage or its competition is deleted. It does not matter whether the
   event is still to come, or whether the dog has been accepted or competes in the end.
3. Groups them by the year in which the stage starts, in UTC. The newest go first, both the years and the events.

**Receives:** only the `identification`, in the path.
**Answers:** 200 with a list of years, each with its events. If the dog has been in none, the list is empty.
- `position`, `totalScore` and `obdxPoints` are empty until the daily job stores the classification, once the trial is
  over.
- If the source of an imported competition does not allow its scores to be published, `restricted` is true and
  `totalScore` and `obdxPoints` are empty. `position` is still sent.

| Error | When |
|---|---|
| 404 | The dog does not exist, or is deleted |

**Reads:** the dog, and one row per event it is in. Not cached.
**Also:** nothing.

---

## GET /dogs/{identification}/index

How the K9X index of a dog has changed: the results it comes from, and its curve over time.

**Who:** anyone.
**Code:** `FetchDogIndex` → `GetDogIndexTimelineServiceCase` → `DogRankIndex` and `DogRankIndexTimeline`

**Use case**
1. Checks that the dog exists.
2. Reads every stored result of the dog that gave it points.
3. Works out the index right after each result, with the ones up to that day. The index is the average of the three best
   results, each worth less as it gets older, and it also goes down as time passes since the last one. While there are
   fewer than three, each missing one counts as 201 or, if it is lower, as the best result.
4. Works out the curve, from the first result until now: at least one point a month, and one at each result and each
   change of slope. Where there is a new result there are two points, before and after it. Once the index has gone down
   as far as it can, 58 months after the last result, the only point left is the final one.

It is calculated in each request. So its last point can differ from the index of `GET /dogs`, which is the one that the
job stored on days 1 and 16 of each month.

**Receives:** only the `identification`, in the path.
**Answers:** 200 with:
- `events`: the results, the oldest first. If the source does not allow the scores to be published, `restricted` is
  true, and `eventScore` and `totalScore` are empty.
- `curve`: the points, each with its date and its index.
- `freshnessDegradationFrom`: when the whole index starts to go down if the dog does not compete again, 6 months after
  its last result.

If the dog has no results, the two lists are empty and there is no date.

| Error | When |
|---|---|
| 404 | The dog does not exist, or is deleted |

**Reads:** the dog, and one row per result. Not cached.
**Also:** nothing.
