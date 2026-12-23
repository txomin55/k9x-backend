# Endpoint guide

What each endpoint of the backend does, without reading the code. The exact fields and their types are in the
contract, `openapi.yaml` in `k9x-oas-definition`; this guide explains what happens behind them.

## Index

| Page | Covers | Endpoints |
|---|---|---|
| [`users.md`](users.md) | Login, session, profile, push, subscriptions and notifications | 9 |
| [`competitions.md`](competitions.md) | Competitions, stages and the messages of a stage | 9 |
| [`events.md`](events.md) | Creating, updating, enrolling, exporting and the proof of an event | 7 |
| [`scoring.md`](scoring.md) | Collections, scores, not competing, yellow and red cards | 8 |
| [`trials.md`](trials.md) | What a visitor sees: stages, classification and event rankings | 4 |
| [`dogs.md`](dogs.md) | The user's dogs, and the public pages of a dog | 8 |
| [`judges.md`](judges.md) | Judges | 4 |
| [`rankings.md`](rankings.md) | The user's rankings, the public ones and the K9X ranking | 8 |
| [`reference.md`](reference.md) | Breeds, countries, disciplines, methodology and extractions | 9 |
| [`operations.md`](operations.md) | Outside the contract: maintenance and running a scheduled job by hand | 4 |

## How to read a section

| Part | What it says |
|---|---|
| **Who** | Who can call it |
| **Code** | The endpoint class, its use case and the class with its rules, if there is one. Start there to read the code |
| **Use case** | What it does, in the order it does it. The first check that fails ends the request |
| **Receives** and **Answers** | What matters about the request and the answer |
| Errors | Each status, and what causes it. What any endpoint can answer is only on this page |
| **Reads** | What it reads from the database, and whether it is cached |
| **Also** | What else it causes: notifications, caches emptied, effects on what other endpoints answer |

An **organizer** is a user who is in the list of organizers. The **support account** is the one that owns the
imports and runs the maintenance.

## What every endpoint shares

A request goes through three filters before it reaches its endpoint, in this order: CORS, maintenance and sign-in.

### Sign-in

- Paths that start with `/secured/` need the header `Authorization: Bearer <access token>`. Without a valid one, the
  answer is a 401 **with no body**.
- An access token lasts 15 minutes. `POST /refresh` gives a new one.
- The backend also remembers the tokens it gave, in memory. So a token stops working before its time when the user
  signs in again, when they sign out, and when the backend restarts.
- On any other path the token is optional. A missing or invalid one is not an error: the request goes on as a
  visitor's.
- Who the user is, and whether they are an organizer, is read from the database and kept in memory for up to 15
  minutes. A new token makes it be read again.

Under `/secured/`, a 401 has two meanings. With no body, there is no valid session. With a body, the session is valid
but the user is not allowed to do that. Only what is reserved for the support account answers 403 instead.

### Maintenance

While maintenance is on, every request gets a 503 with `{"error": "maintenance", "on": true}`, public endpoints
included. These are the exceptions:

- The support account, recognised by its token.
- `GET /maintenance`, `/login`, `/refresh`, `/secured/logout` and `/actuator/...`.
- A request to `/secured/` with a token that is not valid. It gets the 401 of the sign-in, so that the app asks for a
  new token.

Whether maintenance is on is kept in memory for 5 seconds.

### Errors

An error found by the backend's own rules has this body:

```json
{"msg": "Judge not found", "code": 404}
```

`code` repeats the HTTP status. `msg` is a text for the user, in the language of the `Accept-Language` header: Spanish,
English or Portuguese. Without the header it is in Spanish. An endpoint that answers an error in another way says so on
its page.

| Status | When |
|---|---|
| 401 | The user is not allowed to do it or, in `/login` and `/refresh`, could not be identified |
| 403 | It is reserved for the support account |
| 404 | What was asked for does not exist |
| 409 | A dog's identification or origin is already in use, or a discipline does not exist or is not valid |
| 412 | Any other rule is broken. It is the usual one. Scoring also answers it to who is not the collector of a judge, instead of a 401 |
| 500 | Anything unexpected. The text says nothing about the cause, which is in the log |

When the request itself is wrong, it is Spring that answers, before the use case starts. The body is then
`{"title", "status", "detail", "instance"}`, always in English. The usual ones are:

- 400: the body is not valid JSON or does not meet the contract, or a parameter has the wrong type. Also when there is no body,
  if the contract requires it. If it does not, that is a 500, and so is a number out of its limits, such as `size`.
- 404: there is no such path.
- 405: the path exists, but not with that method.
- 415: the body is not sent as JSON.

### CORS

Only the web app's own addresses, and two local ones for development, can read the answers from a browser. An
`OPTIONS` request always gets a 200 and goes no further.
