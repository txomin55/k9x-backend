# Operations

Running the backend: maintenance mode, and starting a scheduled job by hand. These endpoints are not in the contract, so
this page is the only description of their fields.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [GET /maintenance](#get-maintenance) | Whether maintenance is on |
| [PUT /secured/admin/maintenance](#put-securedadminmaintenance) | Turn maintenance on or off |
| [POST /secured/admin/crons](#post-securedadmincrons) | Start a scheduled job by hand |
| [GET /secured/admin/crons/{run}](#get-securedadmincronsrun) | How a job started by hand is going |

All dates are in milliseconds since 1970, in UTC.

---

## GET /maintenance

Says whether maintenance is on. It works during maintenance too.

**Who:** anyone.
**Code:** `GetMaintenance` → `GetMaintenanceServiceCase`

**Use case**
1. Reads since when maintenance is on, if it is.

**Receives:** nothing.
**Answers:** 200 with `on`, true or false, and `since`, the date it was turned on. `since` is null when it is off.

It has no errors of its own.

**Reads:** one row, kept in memory for 5 seconds.
**Also:** nothing.

---

## PUT /secured/admin/maintenance

Turns maintenance on or off. What it blocks is in the [index](README.md#maintenance).

**Who:** the support account.
**Code:** `UpdateMaintenance` → `UpdateMaintenanceServiceCase` → `AuthAssertions`

**Use case**
1. Checks that the body has `on`, and that it is true or false.
2. Checks that the user is the support account.
3. Saves it. Turning on what is already on keeps the date it had.

**Receives:** `{"on": true}` or `{"on": false}`.
**Answers:** 200 with `on` and `since`, the same as [GET /maintenance](#get-maintenance).

| Error | When |
|---|---|
| 400 | `on` is missing or is not true or false. The body is then `{"error": "the body must be {\"on\": true\|false}"}` |
| 401 | There is no valid session |
| 403 | The user is not the support account |

**Reads:** one row, kept in memory for 5 seconds. It writes that row, so maintenance stays on if the backend restarts.
**Also:** it takes effect at once. Turning it off empties the memory of `GET /extractions`, so that what was imported
during the maintenance shows.

---

## POST /secured/admin/crons

Starts one of the scheduled jobs, without waiting for its time. It answers at once, and the job goes on by itself.

**Who:** the support account.
**Code:** `RunCron` → `RunCronServiceCase` → `AuthAssertions`

There are two jobs:

| `cron` | What it does | On its own |
|---|---|---|
| `snapshots` | Stores for good the classification of each event whose trial ended before today and is not stored yet, with the result of each dog. An event that fails is skipped, and tried again the next time | Every day at 01:00 UTC |
| `dog-rank-history` | Adds to the history of each dog its K9X index after each new result, and how much it goes down for not competing. Then it calculates the whole K9X ranking again | Days 1 and 16 of each month, at 02:00 UTC |

The second one works with the results that the first one stores, so the order matters.

**Use case**
1. Checks that the job exists.
2. Checks that the user is the support account.
3. Checks that the same job, started by hand, is not still running. It does not know about the ones that start on their
   own.
4. Starts it.

**Receives:** `cron`, in the query: `?cron=snapshots` or `?cron=dog-rank-history`.
**Answers:** 202 with `cron`, `run`, the id to ask how it is going, and `state`, which is `running`.

| Error | When |
|---|---|
| 400 | `cron` is missing, or there is no such job. For the second, the body is `{"error", "valid"}`, with the jobs there are |
| 401 | There is no valid session |
| 403 | The user is not the support account |
| 409 | That job is still running. The body is `{"error": "already running", "run"}`, with the id of the one running |

**Reads:** nothing before answering. Then, the job:
- `snapshots` reads the events to store and, for each one, everything its classification needs.
- `dog-rank-history` reads all the stored results of every dog and its latest index, in blocks of 200 dogs.

**Also:** what the job stores is what the classifications of past trials, the pages of each dog and the K9X ranking
answer from then on.

---

## GET /secured/admin/crons/{run}

How a job started by hand is going.

**Who:** the support account.
**Code:** `RunCron` → `RunCronServiceCase` → `AuthAssertions`

**Use case**
1. Checks that the user is the support account.
2. Finds the run.

**Receives:** only `run`, in the path: the id that [POST /secured/admin/crons](#post-securedadmincrons) answered.
**Answers:** 200 with:
- `cron` and `run`.
- `state`: `running`, `done` or `failed`.
- `written`: how much it wrote, once done. For `snapshots`, the events stored; for `dog-rank-history`, the indexes
  added. The events that `snapshots` skipped do not count, and are only in the log.
- `error`: why it failed.
- `started` and `ended`. `ended` is null while it runs.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 403 | The user is not the support account |
| 404 | There is no such run, or it is no longer remembered |

**Reads:** nothing. The last 50 runs are kept in memory, and are lost when the backend restarts. The runs that start on
their own are not there.
**Also:** nothing.
