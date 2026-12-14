# API compatibility

The server updates itself, while a new app takes days to reach everyone through Google Play. Self-hosters update their
server when they like, but the app updates itself. So for a while both sides talk to older versions of each other.

## API levels

An API level is a number we raise by hand, together with the date it was added. Raise it when:

- a change would break the other side at the previous level, or
- the app starts to use something new on the server.

Release server and app with the new level at about the same time.

- Server: `ApiLevel`, one constant per level and the `SUPPORTED` list.
- App: `SERVER_API_LEVELS` in `src/api/apiLevel.ts`.

Both lists are oldest first. The last entry is the side's own level.

## The rule

Every incompatible change gets a new level, and its compatibility branch goes into the same PR. No tool checks this,
reviews do, in both directions.

Before making a field required, check if it can be optional, with a default that keeps the old behaviour. Then old
apps need no branch on the server. Unknown fields are ignored on both sides (`ApiCompatibilityIntegrationTest`).

## Handshake

- The app sends `CookPal-Api-Level` with every request.
- Signed in, it reads `GET /api/v1/instance/api-level`: `{level, minClientLevel}`. This is not public, so nobody can
  tell from outside how old a server is. A 404 means a server from before API levels: level 1.
- A request without the header gets the newest level. That covers the Home Assistant integration, scripts and apps
  from before API levels. A change that breaks the API key endpoints needs a matching integration release.
- Before signing in nothing is checked. Public screens go by the feature flags of `/api/v1/instance`.
- Signing in reads the level before it finishes, so the first requests already suit the server. The app keeps it
  across updates and reads it again on every return to the app.
- On a mismatch the app shows a snackbar once per run of the app and sign in: "App outdated" (with "Update" on
  Android) or "Server outdated". Nothing is blocked: the server accepts every level, and a mismatch usually breaks
  one feature, not the app.

The admin panel's "API levels" screen counts signed-in devices by the level their app sent last, within a chosen
number of days. That shows how long old apps stay around before a level can go.

## Branches

A branch names the newest old level it serves. Deleting that level then breaks the build exactly where the old code
is.

Server, changed behaviour. The controller takes Spring's `Version` of the request:

```java
@PostMapping("/suggestions")
public Suggestions suggest(@RequestBody SuggestionRequest request, Version client) {
    if (ApiLevel.atMost(client, ApiLevel.L1)) {
        // what level 1 apps expect
    }
}
```

Server, changed request or response shape: two mappings, the old one with `version = ApiLevel.L1`, the new one with
`version = ApiLevel.L2 + "+"`. Mappings without `version` serve every level.

App, in a component or with `getState()` in a `queryFn`:

```ts
const oldServer = useAppSelector(selectServerAtMost(1));
```

`selectServerAtMost` only takes levels from `SERVER_API_LEVELS`, so a deleted level is a type error. Until the
level is known, the server counts as speaking the app's level.

## Expiry

An old level is served until 5 newer levels exist and the level after it is at least 1 month older than the newest.
This holds both ways: the server for old apps, the app for old servers. It is measured against the newest level, not
today, so CI never turns red on its own.

`ApiLevelTest` and `apiLevel.test.ts` fail when a level has expired. Delete it and fix what the compiler points to:
remove the old branches, and drop `version` from mappings that start at the deleted level.

## Adding a level

1. Server: add `L2 = "2"` to `ApiLevel` and `new Release(L2, date)` to `SUPPORTED`.
2. App: add `{level: 2, added: date}` to `SERVER_API_LEVELS`, with the same date.
3. Write the compatibility branches for both directions.
4. Release server and app together.
