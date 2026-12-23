# Users

Signing in and out, the profile of the user, and what they are told: push notifications, the inbox and the events they
follow.

What every endpoint shares, such as the sign-in and the format of the errors, is in the [index](README.md).

| Endpoint | For |
|---|---|
| [POST /login](#post-login) | Sign in with Google |
| [POST /refresh](#post-refresh) | Get a new access token |
| [POST /secured/logout](#post-securedlogout) | Sign out |
| [GET /secured/user](#get-secureduser) | The profile of the user |
| [PATCH /secured/subscriptions](#patch-securedsubscriptions) | Follow events, or stop following them |
| [POST /secured/set-notification-setup](#post-securedset-notification-setup) | Register a device for push notifications |
| [PUT /secured/notification-enabled](#put-securednotification-enabled) | Turn push notifications on or off |
| [GET /secured/notifications](#get-securednotifications) | The inbox of the user |
| [PUT /secured/notifications/seen](#put-securednotificationsseen) | Mark notifications as seen |

---

## POST /login

Signs in with a Google account. The first time, it also creates the user.

**Who:** anyone.
**Code:** `Login` → `LoginServiceCase` → `AccessTokenIssuer`

**Use case**
1. Exchanges the code with Google for the identity of the user, and checks that identity.
2. Creates an access token, which lasts 15 minutes, and a refresh token, which lasts 30 days.
3. If there is no user with that email, creates it with the picture of the Google account, push notifications on and no
   events followed. It is not an organizer: no endpoint can make it one.

**Receives:** `code`, the authorization code that Google gave.
**Answers:** 200 with the access token as plain text. The refresh token goes in a cookie that scripts cannot read.

| Error | When |
|---|---|
| 401 | The code is missing or blank, Google does not accept it or cannot be reached, or the identity is not valid |
| 500 | The user is new, and their email is longer than 50 characters or the address of their picture longer than 255 |

**Reads:** one user, by their email. Not cached. A new user writes two rows: the user and their empty list of followed
events.
**Also:** calls Google. The access tokens that the user had stop working. The picture is only saved the first time: it
is not updated in later sign-ins.

---

## POST /refresh

Gives a new access token, without signing in again.

**Who:** anyone who signed in less than 30 days ago. It needs the cookie of `POST /login`, not an access token.
**Code:** `Refresh` → `RefreshServiceCase` → `AccessTokenIssuer`

Two classes have this path: `Refresh`, written by hand, and the controller generated from the contract, which has
nothing behind it. The `Accept` header decides which one answers:
- Without the header, or with `*/*` alone, `Refresh` does.
- If it names `text/plain` or `application/json`, the generated one does: a 501 with no body.

**Use case**
1. Checks the refresh token of the cookie.
2. Creates an access token, which lasts 15 minutes.

**Receives:** nothing but the cookie.
**Answers:** 200 with the access token as plain text, and the cookie again. The refresh token inside is the same one, so
the 30 days still count from the sign-in.

| Error | When |
|---|---|
| 401 | The cookie is missing, or its token is not valid or has expired |
| 501 | The `Accept` header names `text/plain` or `application/json` |

**Reads:** nothing.
**Also:** the next request with the new token reads again who the user is and whether they are an organizer.

---

## POST /secured/logout

Signs the user out.

**Who:** any signed-in user.
**Code:** `Logout` → `LogoutServiceCase`

**Use case**
1. Forgets the access token of the user.

**Receives:** nothing.
**Answers:** 200 with no content, and removes the cookie of the refresh token.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing.
**Also:** the access tokens that the user has on other devices stop working too. The devices registered for push
notifications stay registered.

---

## GET /secured/user

The profile of the signed-in user.

**Who:** any signed-in user.
**Code:** `GetUserData` → `GetUserSubscriptionsServiceCase` and `GetNotificationsEnabledServiceCase`

**Use case**
1. Reads the events that the user follows.
2. Reads whether they have push notifications on.

**Receives:** nothing.
**Answers:** 200 with:
- `name`: the part of the email before the `@`.
- `email`, `image` and `organizer`, which come from the sign-in.
- `subscriptions`: the ids of the events they follow. Events that finished or were deleted are not taken out.
- `notificationsEnabled`.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** two rows, by the id of the user. Not cached. `image` and `organizer` are the ones the sign-in keeps in
memory, so a change can take up to 15 minutes to show.
**Also:** nothing.

---

## PATCH /secured/subscriptions

Follows one or more events, or stops following them. Who follows an event gets the messages that its organizer sends.

**Who:** any signed-in user.
**Code:** `UpdateSubscription` → `UpdateUserSubscriptionServiceCase` → `CompetitionAggregate`

**Use case**
1. Checks that `kind` is `EVENT`, the only one there is. Upper or lower case does not matter.
2. If there are no ids, it ends here and changes nothing.
3. To follow, checks each event in the order received: that it exists, that it is not deleted and that it is not
   finished. An event is finished from the day after its trial ends (in UTC), or when no competitor has anything left to
   be scored. To stop following, it checks nothing.
4. Saves the change for all the events. If one of them fails, none is saved.

Following an event twice is not an error, and neither is to stop following one that was not followed.

**Receives:** `kind`, `ids` and `subscribe`. If `subscribe` is missing, it counts as false.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 404 | One of the events to follow does not exist |
| 412 | `kind` is missing or is not `EVENT`, or one of the events to follow is deleted or finished |

**Reads:** to follow, the whole competition of each event (stages, events, competitors, exercises, judges, scores and
cards), once per id even if they share it. To stop following, nothing. Not cached.
**Also:** nothing.

---

## POST /secured/set-notification-setup

Registers a device, so that the user gets push notifications on it.

**Who:** any signed-in user.
**Code:** `RegisterPush` → `RegisterPushSubscriptionServiceCase`

**Use case**
1. Saves the device for the user. If its `endpoint` is already registered, it changes nothing: neither the keys nor the
   user it belongs to.

**Receives:** `endpoint`, `auth` and `p256dh`, as the browser gives them.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |
| 500 | The body or one of its values is missing, or a value is too long (500 for `endpoint`, 255 for the other two) |

**Reads:** nothing. It writes one row at most.
**Also:** the device is removed on its own when a notification is sent and its push service answers that it no longer
exists.

---

## PUT /secured/notification-enabled

Turns push notifications on or off for the user, on all their devices at once.

**Who:** any signed-in user.
**Code:** `SetNotificationsEnabled` → `SetNotificationsEnabledServiceCase`

**Use case**
1. Saves the choice.

**Receives:** `enabled`.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 400 | `enabled` is missing |
| 401 | There is no valid session |
| 500 | There is no body |

**Reads:** nothing. It changes one row.
**Also:** while they are off, notifications still reach the inbox. The devices stay registered, so turning them on again
is enough.

---

## GET /secured/notifications

The inbox of the user: everything they have been told, seen or not.

**Who:** any signed-in user.
**Code:** `GetNotifications` → `GetNotificationListServiceCase`

**Use case**
1. Reads the notifications of the user, the newest first.

**Receives:** nothing.
**Answers:** 200 with a list of `id`, `timestamp`, `type`, `metadata` and `seen`. There is no text to show: `type` says
what happened and `metadata` gives the details. The types are:
- `NEW_ENROLL`: somebody enrolled a dog in an event that the user created.
- `EVENT_NOTIFICATION`: a message from the organizer of an event. Its text is in `metadata`, under `content`.

With no notifications, the list is empty.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** all the notifications of the user, with no pages. No endpoint deletes them, so the list only grows. Not
cached.
**Also:** nothing. Reading them does not mark them as seen.

---

## PUT /secured/notifications/seen

Marks notifications of the inbox as seen.

**Who:** any signed-in user.
**Code:** `MarkNotificationsSeen` → `MarkNotificationsSeenServiceCase`

**Use case**
1. If there are no ids, it ends here and changes nothing.
2. Marks as seen the ones that belong to the user. The ids that do not exist, belong to somebody else or are not a
   number are ignored, with no error.

**Receives:** `markSeen`, a list of ids. There is no way to mark all of them without sending their ids, or to mark one
as not seen.
**Answers:** 200 with no content.

| Error | When |
|---|---|
| 401 | There is no valid session |

**Reads:** nothing. It changes one row per notification.
**Also:** nothing.
