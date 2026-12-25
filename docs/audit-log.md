# Audit log

The audit log records every change somebody makes through the API: who, what, on which entity, and how it ended. Its
purpose is debugging and observability ("why does this list look like this", "why did that import fail", "what
broke after the release"). The admin statistics are read from it where they are about what people do, but they are a
side product.

## Rule for every feature

**Every endpoint that changes something is audited.** A `@PostMapping`, `@PutMapping`, `@PatchMapping` or
`@DeleteMapping` carries `@Audited(AuditAction.X)`, with an action of its own. `AuditInterceptor` writes the entry
when the request completes, whatever the outcome, refusals by the rate limiter included. `AuditArchitectureTest` fails
for a changing endpoint without it. A POST that only reads (it needs a body a GET cannot carry, like the diet preview)
says so with `@NotAudited`, and so do the pieces of a backup upload, whose completion is audited, and the token refresh:
the app sends one every few minutes, which would bury every real change. Downloading a backup changes nothing but is
audited too, since it hands out the whole database.

A feature adds the facts that explain its outcome to the running entry through `AuditContext`: the importer that read
a link, how many items a sync added from a suggestion. It never writes entries itself.

- **Target:** `AuditAction` names the target's type and, where the path holds its id, the path variable; that id
  always wins when it is a number, UUID or ISO date (anything else is what a caller typed and is left out).
  Otherwise the controller names the target's id (`audit.target(id)`), typically the entity it just created.
  Services do not, because they call each other: saving a recipe creates ingredients.
- **Actor:** an entry's user is whoever is signed in. Signing in and out name the account themselves
  (`audit.actor(...)`), since nobody is signed in during those requests; signing up names it once the new account is
  committed (`audit.actorOnceCommitted(...)`).
- **Household:** `PlanScopes` records the household a plan endpoint acts in.

## An entry

| Field | Content |
|---|---|
| `at` | Server time the request completed |
| `user` | The acting account; empty for anonymous calls, and once the account is deleted |
| `household` | The household the change was made in, if any |
| `action` | `AuditAction`, e.g. `RECIPE_IMPORTED`, `SHOPPING_OPS_APPLIED` |
| `outcome` | `SUCCEEDED` (2xx), `REFUSED` (4xx), `FAILED` (5xx) |
| `status` | The HTTP status |
| `reason` | The API error code of a refusal or failure, never an exception message |
| `target` | Type and id of the entity acted on, when there is one |
| `credential` | `SESSION` (the app or the admin panel), `API_KEY` (e.g. Home Assistant) or `NONE` |
| `details` | Facts from `AuditContext`, keyed by `AuditDetail` |

## Who sees it

Administrators only, through the admin endpoints under `AdminPaths.BASE` (the admin panel). No user endpoint reads
it, not even a person's own entries.

## What never goes in

Nothing a person wrote or that identifies them beyond their account id: no names, titles, ingredient or item names,
notes, free text, mail addresses, full URLs (an import keeps the host only), IP addresses, tokens, passwords or
exception messages. `AuditDetail` admits only enum constants, counts, flags, hosts and code names (an importer's
class), and leaves out any other value with a warning, so free text cannot be added by accident. The admin panel
resolves account and household ids to mail addresses and household names when it shows the log; the log itself does
not hold them.

## Retention

Entries are kept 12 months (`AuditLogDeletionJob`). Deleting an account empties `user` on its entries, which keeps
them as anonymous counts.
