# Database: recipe classification, diets, weekplan generation, shopping lists and the food diary

What the later migrations, from `V21` on, added, and why each column is there. This is not a full
schema reference; it covers the tables and columns behind recipe suggestion, recipe diets, the
catalogue's diet classes, generated weekplans, shopping lists and the food diary. For the food
catalogue itself see [`catalogue.md`](catalogue.md).

Schema changes are Flyway migrations in `src/main/resources/db/migration/`, applied at startup and
**immutable once released**. Bulk data is never shipped as a migration: the catalogue dataset,
diet classes included, ships as files in the jar and is imported afterwards (§6 of the nutrition
plan), so a dataset correction never needs a schema change.

---

## Two rules the schema exists to enforce

Almost every column below serves one of two rules. They are worth reading first, because they
explain why so many values are recorded in pairs.

1. **A decision a person made is never overwritten by one a machine made.** So wherever a value can
   be derived, the schema records *who decided it*. A run only ever touches values it can show a run
   derived; everything else is a person's.
2. **What cannot be read is recorded, not guessed.** A run that cannot classify a recipe writes down
   why, rather than picking the likeliest answer. The recipe keeps no value at all, which the
   application treats as "unknown" rather than as "plant-based" or "suits no meal".

A third rule follows from the first two: **every automatic change is reversible**, so a run records
what each recipe had before it touched it.

---

## Recipe: what a recipe is

### Diet (`recipe.recipe_type`)

| Column | Type | Meaning |
|---|---|---|
| `recipe_type` | smallint | `VEGAN`, `VEGETARIAN` or `MEAT`, stored as the enum's **ordinal** (0, 1, 2; it predates the rest of this work). Null means unknown, which is not the same as vegan |

The ordering is load-bearing: the scale runs from least to most restrictive, and a recipe's diet is
the **strictest** of its ingredients'. Because it is stored as an ordinal, a new level may only ever
be appended, never inserted, and `V3` pins the range with `CHECK (recipe_type >= 0 AND
recipe_type <= 2)`, so adding one means widening that constraint, re-deriving every classified
recipe, and rebuilding the shipped dataset. **Fish counts as `MEAT`**; there is no pescatarian level.

The recipe holds only the value. Who decided it lives in `derived_classification` (below), so the
recipe table does not grow three bookkeeping columns for every attribute that can be classified.

### Dish role (`recipe.dish_role`)

| Column | Type | Meaning |
|---|---|---|
| `dish_role` | varchar(16) | What a recipe is when it is not a dish of its own: `SIDE` (served alongside one: rice, a side salad) or `COMPONENT` (goes into or onto another dish: a sauce, a dip, a dough, a stock). Null for a dish |

Sides and components are never planned or suggested. **Null counts as a dish**, so no recipe
disappears for missing metadata; a dish says which meals it suits in `recipe_meal_type`. Set by the
recipe's owner, in the app as one question with the meal types.

### Meal types (`recipe_meal_type`)

Which meals a recipe suits, as a set: most dishes are honestly both lunch and dinner.

| Column | Type | Meaning |
|---|---|---|
| `recipe_id` | bigint → `recipe` | Cascades on delete |
| `meal_type` | varchar(16) | `BREAKFAST`, `LUNCH`, `DINNER`, `SNACK` or `DESSERT`. Primary key together with `recipe_id` |

**No rows for a recipe means unknown, and unknown stays eligible** for every meal filter except
breakfast, where offering an untagged dinner is the most visible kind of wrong. A filter here only
ever narrows; it never hides a recipe for missing metadata.

Meal types are **only ever set by the recipe's owner**. Deriving them was tried and set aside:
reading a meal off a title produced too many confident wrong answers, and a wrong meal type is worse
than none because it takes a recipe *out of* the meals it really suits. Should it come back, it is a
new classification kind (below), not new columns.

---

## Catalogue food: whether a food is animal

| Column | Type | Meaning |
|---|---|---|
| `catalogue_food.diet_class` | varchar(16) | `VEGAN`, `VEGETARIAN` or `MEAT`: the same three-level scale a recipe carries, deliberately, so a recipe's diet is simply the strictest of its foods'. **Fish counts as `MEAT`** |
| `catalogue_food.diet_class_origin` | varchar(16) | `DATASET` where the shipped dataset said so, `ADMIN` where an operator corrected it |

A `CHECK` keeps the two columns in step: a class without an origin would be a decision nobody can
attribute, and an origin without a class would claim somebody decided nothing.

The origin is what makes a correction durable. A dataset import overwrites `DATASET` classes and
leaves `ADMIN` ones alone, so an operator's correction survives every later release. Unlike names
and nutrients, the diet class **may be corrected on a dataset food**: the shipped value is a reading
of a text description, not a measurement, so an operator who knows the food outranks it.

Where the shipped values come from (BLS food-group letters, with a curated exception list) is
described in `catalogue-data/README.md` under *How the build decides*.

---

## Classification runs: changing many recipes under review

A run over everybody's recipes is not something to do blind, so it works the way ingredient
relinking already does: **preview → decide → apply → revert**. Nothing changes a recipe until a
person applies the run.

Relink runs and classification runs share that lifecycle in code (`ReviewedRun`): the status, the
counts `proposal_count` / `applied_count` / `skipped_count`, `started_by_user_id`, `applied_at` and
`reverted_at` mean the same in `ingredient_relink_run` and `recipe_classification_run`. A step out of
order (applying a run that is not previewed, reverting one that is not applied, applying with
nothing accepted) is refused with `409 CONFLICT` for both.

The run machinery does not know what it classifies. Each *kind* (`DIET` today) supplies where its
value lives on a recipe and how to read it; runs, proposals and provenance store values as the kind
encodes them. Adding a kind adds no columns, only a value to the `kind` checks below.

### `recipe_classification_run`

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `recipe_classification_run_seq` |
| `kind` | varchar(16) | What the run classifies. `DIET` is the only kind today |
| `scope` | varchar(32) | Which recipes it looked at: `NEVER_CLASSIFIED` (the normal backfill: no value yet) or `DERIVED_ONLY` (re-read what earlier runs derived, e.g. after a dataset release). A person's value is in neither |
| `status` | varchar(16) | `PREVIEWED` → `APPLIED` → `REVERTED`, or `DISCARDED` |
| `basis` | varchar(64) | What the values were read from (for diets, the dataset release), so a later run explains a different outcome |
| `proposal_count` | integer | Recipes the run could decide about |
| `unreadable_count` | integer | Recipes it looked at and could not read |
| `skipped_count` | integer | Accepted, but changed since the preview and so left alone by apply |
| `applied_count` | integer | Recipes actually changed |
| `started_by_user_id` | bigint → `cookpal_user` | Null if the account is deleted later |
| `applied_at`, `reverted_at` | timestamptz | `applied_at` is also when every value the run derived was derived |
| `created_on`, `last_change` | timestamptz | From `AuditableEntity` |

### `recipe_classification_proposal`

One row per recipe the run looked at.

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `recipe_classification_proposal_seq` |
| `run_id` | bigint → `recipe_classification_run` | Cascades on delete; indexed |
| `recipe_id` | bigint → `recipe` | Cascades on delete |
| `proposed_value` | varchar(64) | What the run would make of it, encoded by the kind (`MEAT`); null when it could not be read |
| `previous_value` | varchar(64) | What the recipe had, so a revert restores exactly that |
| `previous_run_id` | bigint → `recipe_classification_run` | The run that derived the previous value; null where a person chose it or there was none. A revert hands the value back to that run rather than to nobody |
| `decision` | varchar(16) | `PENDING`, `ACCEPTED`, `REJECTED`, or `SKIPPED`: the run's own decision, meaning it looked and deliberately left the recipe alone |
| `reason` | varchar(512) | **Why**, in words a reviewer can check: `MEAT because of Hackfleisch`, or `not linked to the catalogue: Suppengrün` |

`reason` is not decoration. A bare "this recipe is MEAT" cannot be reviewed, and the column that
names the blocking ingredient turns the run into a work queue: link that ingredient and the recipe
becomes classifiable on the next run.

Applying re-checks each recipe and skips any whose value, or whose deriving run, changed since the
preview, so a run can never step on an owner who edited their recipe while the run sat waiting for
review.

### `derived_classification`: which values a run derived

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `derived_classification_seq` |
| `recipe_id` | bigint → `recipe` | Cascades on delete. Unique together with `kind` |
| `kind` | varchar(16) | Which of the recipe's values is meant |
| `run_id` | bigint → `recipe_classification_run` | The run that derived it; indexed. A revert restores only recipes still marked with that run, so it cannot undo a later run's work |

**A value without a row is a person's.** That covers every diet set before runs existed (no
backfill needed) and any code path that knows nothing about classification: forgetting to record
provenance can never hand a person's choice to a run, it can only protect a derived one.

When a person *changes* a derived value (the owner in the app or an operator in the admin panel),
the row is deleted and the value is theirs from then on. Saving a recipe without changing it (to fix
its title, say) keeps the row: that is not a decision about its diet.

---

## Recipe nutrition summary: a cache for ranking

`recipe_nutrition_summary` (`V24`) holds each recipe's nutrition as last computed, so a whole
cookbook can be ranked by calories without recomputing every recipe. Suggesting recipes and
planning a week read it; showing one recipe does not, and still computes on demand.

It is **a cache with a stated provenance, never a second source of truth**. Nothing ever edits a
row: anything that could move the numbers deletes it, and the next read computes it again.

| Column | Type | Meaning |
|---|---|---|
| `recipe_id` | bigint → `recipe` | Primary key, shared with the recipe. Cascades on delete |
| `per_serving_basis` | boolean | True where the values are per serving; false where the recipe has no servings and they are for the whole recipe |
| `energy_kcal` … `salt` | real | The nine nutrient values, in the same columns `catalogue_food` uses |
| `quality` | varchar(16) | `COMPLETE`, `INCOMPLETE` (shown with a warning) or `UNAVAILABLE` (too uncertain to show, or to rank on) |
| `warning_count` | integer | Lines that may move the values noticeably |
| `main_food_id` | bigint → `catalogue_food` | The ingredient contributing the most grams: what "another pasta dish" means when a week is spread over different foods. Set null if that food is deleted, rather than losing the row |
| `main_food_gram_share` | real | Its share of the weighed grams, 0 to 1 |
| `computed_at` | timestamptz | |
| `dataset_label` | varchar(64) | The dataset release the values were read from. A row from an older release is treated as missing |

When a row is dropped:

- **The recipe is saved** through the app or the admin panel. `RecipeService` publishes a
  `RecipeChangedEvent`; it does not know the cache exists.
- **The catalogue changes**: a dataset import, a corrected custom food, a relink, a merge. Every
  row is dropped: working out which recipes a changed food affects costs more than recomputing the
  ones anybody actually asks for.
- **A new dataset ships**: rows carrying an older `dataset_label` are ignored on read, which also
  covers a row written before a restart onto a new release.

**A missing row therefore means "not computed yet", never "this recipe has no nutrition".**

---

## Weekplan generation (`V25`)

A cook answers the planning wizard once and keeps the answers as a **profile**; each "plan my week"
makes a **draft** from it. A draft is a proposal: it reaches the weekplan only when the cook accepts
it, and accepting adds meals to the days without removing anything planned by hand.

### `planning_profile`

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `planning_profile_seq` |
| `owner_user_id` | bigint → `cookpal_user` | Cascades on delete |
| `name` | varchar(255) | "Normale Woche", "Low Carb" |
| `default_profile` | boolean | The one the wizard opens with; the service keeps exactly one per cook, and the first profile is it |
| `household_size` | integer | How many people eat; a meal is planned for this many servings. Default 2 |
| `diet` | varchar(16) | **Hard filter**: a recipe must be this diet or less restrictive, and an unclassified recipe never passes. Null means no restriction |
| `meat_meals_per_week` | integer | Soft budget; null means no limit. Fish counts as meat |
| `kcal_per_day` | integer | Soft; what the meals with no target of their own share evenly, after those that have one. Null leaves calories out |
| `macro_style` | varchar(16) | `BALANCED`, `LOW_CARB`, `LOW_FAT`, `HIGH_PROTEIN`; soft |
| `cooldown_weeks` | integer | A recipe in the saved weekplan within this many weeks is not suggested again, unless the cookbook has nothing else. Default 2 |
| `leftovers_allowed` | boolean | Whether a recipe that makes enough is eaten again the next day. Default true |
| `spread_variety` | boolean | Keep the same main food and recipe group off neighbouring days. Default true |
| `created_on`, `last_change` | timestamptz | From `AuditableEntity` |

Only the diet and avoided ingredients are hard filters. Everything else is scored, so a real
cookbook always yields a plan with a named compromise rather than an empty week.

### `planning_profile_meal`

One row per meal of the day that is planned at all; a meal without a row is never planned.

| Column | Type | Meaning |
|---|---|---|
| `profile_id` | bigint → `planning_profile` | Cascades on delete |
| `meal_type` | varchar(16) | As in `recipe_meal_type` |
| `schedule` | varchar(160) | The weekdays it is cooked, each with its effort (`SIMPLE`, `ANY` or `ELABORATE`, judged against the cook's own cookbook), e.g. `MONDAY:SIMPLE,SATURDAY:ELABORATE`. On the other days the meal is a **gap** the cook fills themselves (a Butterbrot, the canteen, takeaway). The app fills the days from a weekly count, weekend first, unless the cook picks them |
| `target_kcal` | integer | Per serving. Null takes an even share of what `kcal_per_day` leaves after the meals with a target of their own |

### `planning_profile_pantry` and `planning_profile_avoided`

| Column | Type | Meaning |
|---|---|---|
| `planning_profile_pantry.ingredient_id` | bigint → `ingredient` | Something the cook has and wants used up |
| `planning_profile_pantry.amount`, `unit` | real, varchar(32) | How much. Where it resolves to grams, the plan spends it as a budget; without an amount it is worth one recipe. Once used up, further recipes using it are mildly penalised, so the plan uses it up rather than serving it all week |
| `planning_profile_avoided.ingredient_id` | bigint → `ingredient` | **Hard filter**: never planned, variants included. Where any ingredient is avoided, a recipe with an unlinked ingredient is excluded too, because it cannot be shown to be free of it |

Both cascade when the ingredient or the profile is deleted.

### `plan_draft`

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `plan_draft_seq` |
| `owner_user_id` | bigint → `cookpal_user` | Cascades on delete |
| `profile_id` | bigint → `planning_profile` | The answers it was made from. Set null when the profile is deleted; the service first discards the profile's open drafts, so only closed ones outlive it |
| `start_date`, `days` | date, integer | The period; 1 to 14 days |
| `seed` | bigint | Makes the draft reproducible; drawing everything again is a new seed |
| `status` | varchar(16) | `DRAFT` (open), `ACCEPTED` or `DISCARDED`. Only an open draft can be changed |

### `plan_draft_slot`

One row per meal of the period.

| Column | Type | Meaning |
|---|---|---|
| `id` | bigint | From `plan_draft_slot_seq` |
| `draft_id` | bigint → `plan_draft` | Cascades on delete; indexed |
| `plan_date`, `meal_type` | date, varchar(16) | Which meal |
| `kind` | varchar(16) | `COOKED`, `LEFTOVER` (eaten from another slot's cooking) or `GAP` (left to the cook; never written to the weekplan) |
| `recipe_id` | bigint → `recipe` | Null for a gap, and for a meal the cookbook had nothing for. Set null if the recipe is deleted |
| `servings` | integer | What to cook: the household, doubled where the next day eats the leftovers |
| `leftover_of_id` | bigint → `plan_draft_slot` | For a leftover, where it is cooked. Cascades, since no cooking means no leftovers |
| `locked` | boolean | Kept as it is when the rest of the draft is drawn again |

Two `CHECK`s keep slots honest: a gap has no recipe, and a leftover always names its origin.

### `plan_draft_slot_term`

Why each recipe was placed, term by term (`cooldown`, `effortFit`, `pantry`, …), so the draft can
explain itself. The key is stable and the client writes the sentence in the reader's language.

| Column | Type | Meaning |
|---|---|---|
| `slot_id` | bigint → `plan_draft_slot` | Cascades on delete |
| `term` | varchar(32) | The term's key |
| `term_value` | double | Its signed contribution to the score |

## Shopping lists (`V31`, `V32`)

`V31` gives catalogue foods an `aisle` (where a shop sells them), a `shopping_tile` flag and an
`icon`, all owned by the dataset, and renames `nutrition_dataset_import` to
`catalogue_dataset_import`. `V32` adds the lists.

A list is synced by version rather than by time: every item change takes the list's next
`version`, and a device asks for what changed since the version it holds. Deletes are therefore
tombstones, so that a device learns of them; the nightly housekeeping purges old ones and records
how far in `purged_version`.

### `shopping_list`

| Column | Type | Meaning |
|---|---|---|
| `owner_user_id`, `household_id` | bigint, varchar(36) | Exactly one is set, as for weekplan days. Both cascade |
| `name` | varchar(64) | Null for an unrenamed default list, which the app names in the reader's language |
| `default_list` | boolean | One per scope, by partial unique index; made the first time the scope's lists are asked for |
| `version` | bigint | Raised by every item change; writers of one list take a row lock, so it never repeats |
| `purged_version` | bigint | Tombstones up to here are gone: a device behind it is sent the whole list |

### `shopping_item`

| Column | Type | Meaning |
|---|---|---|
| `id` | varchar(36) | Chosen by the device, so an item added offline can be changed before it was synced |
| `name_key` | varchar(120) | Lower case, single-spaced; unique per list among items not deleted |
| `spec` | varchar(200) | Amount or note as free text; adding a name already on the list appends to it |
| `aisle`, `aisle_manual` | varchar(32), boolean | Placed by the catalogue unless a person chose; a person's choice is never re-derived |
| `status`, `bought_at` | varchar(16), timestamp | `ACTIVE` or `BOUGHT`; the newest 60 bought stay as "recently bought" |
| `added_by_user_id` | bigint → `cookpal_user` | Set null when that account is deleted |
| `version`, `deleted` | bigint, boolean | The list version of the item's last change; a tombstone keeps its row until purged |

`shopping_item_source` holds the meals an item was imported for; `shopping_applied_op` the op ids a
device sent, for a week, so a batch retried after a lost answer is not applied twice;
`shopping_staple` what a person left unticked in imports, and whether three times in a row made it a
staple. `cookpal_user.shopping_provider` says whether imports go to the CookPal list or to Bring.

## Shopping suggestions (`V42`, `V56`)

A list remembers what was on it and learns which products it buys at a steady rhythm, to suggest them when
they are due again. Names the catalogue is certain mean the same count as one product: "Knoblauch" and
"Knoblauchzehen". Suggestions are not items: devices read them from the regular items, which say in
which windows of time each is shown. `shopping_item.listed_at` is when an item last went onto its list
from not being on it (asking for more does not move it). Times come from the device that made the change,
trusted for 30 days back. `cookpal_user.shopping_suggestions` only says whether the app shows
suggestions. `V42` also moves shopping tiles to a feature fact table and drops `catalogue_food.shopping_tile`.

### `shopping_list_event`

One change a person made to an item of a list: added, ticked off, put back, removed, or one edited field
(`kind`). It is the list's history screen, and what the list learns its purchases and earlier entries from.
What the server does by itself is not recorded. An item taken off within two minutes of going on the list
leaves no events, and a tick taken back within two minutes deletes its `BOUGHT`. The nightly housekeeping
deletes events older than a year. Cascades with its list; `shopping_list_event_source` holds the meals an
addition was imported for.

| Column | Type | Meaning |
|---|---|---|
| `item_id` | varchar(36) | The item it happened to, kept after the item is purged; a slip forgets that item's events under any name |
| `at` | timestamp | By the clock of the device that made the change |
| `kind` | varchar(16) | `ADDED`, `RESTORED`, `BOUGHT`, `REMOVED`, `RENAMED`, `SPEC_CHANGED`, `AISLE_CHANGED`, `PRIORITIZED`, `UNPRIORITIZED` |
| `name_key`, `name`, `aisle`, `icon` | | The item after the change |
| `product_key` | varchar(120) | What the name buys: `item:` and a non-food item's key, `food:` and a catalogue food's key, or else the name key. Looked up again every night, as the catalogue changes |
| `spec`, `previous_name` | varchar | The amount asked for or set; the name before a rename |
| `actor_user_id` | bigint → `cookpal_user` | Who made it; set null when that account is deleted |

### `shopping_regular`

What a list learned from buying one product under any name, recomputed from its latest purchases
whenever one is written or taken back, and at night when one of its names came to count as another
product. The windows a device shows its suggestion in follow from `suggest_at` and the rhythm: half a
rhythm long (2 to 7 days), back one rhythm later, until three rhythms pass without a purchase. Unique
per list and product; cascades with its list.

| Column | Type | Meaning |
|---|---|---|
| `product_key` | varchar(120) | As in `shopping_list_event` |
| `name`, `aisle`, `icon` | | As it was last bought |
| `rhythm_seconds` | bigint | The median gap between recent shopping trips; null while the purchases make no rhythm |
| `last_bought_at` | timestamp | The latest purchase |
| `suggest_at` | timestamp | When the suggestion is first shown; "not now" moves it. Null while muted or without a rhythm |
| `muted` | boolean | Somebody chose not to have it suggested; such a row is kept even without purchases |

### `shopping_tile` and `shopping_tile_name`

The catalogue foods a shopping list offers to tap, and the word each shows per language (often not the
food's display name: "Reis" rather than "Reis poliert"). Filled by the dataset import, cascades with the food.

## Meals taken back from shopping lists (`V45`)

Removing a meal from the weekplan can take back what was put on a shopping list for it, so each source
says which meal it is and what that meal asked for. A meal keeps its `weekplan_day_recipe.id` while its
day is edited. Both columns are on `shopping_item_source` and on `shopping_list_event_source`; sources
written before `V45` have neither and are never taken back.

| Column | Type | Meaning |
|---|---|---|
| `meal_id` | varchar(36) | The `weekplan_day_recipe` the item was imported for; no foreign key, since the meal may be gone. Null for a recipe imported from the recipe screen |
| `spec` | varchar(255) | That meal's part of the item's spec, one or more consecutive " + " parts; null when the meal asked for no amount |

## Kitchen tool facts (`V41`)

`V41` adds `catalogue_food.water_g_per_100g`, the water content both sources state, and two feature facts
tables (see [catalogue.md](catalogue.md#core-food-and-feature-facts)). The dataset import replaces their rows with
each release's; nothing else writes them. Their rows go with their food.

### `seasonal_produce` and `seasonal_produce_month`

| Column | Type | Meaning |
|---|---|---|
| `catalogue_food_id` | bigint → `catalogue_food` | The primary key: one row per fruit or vegetable of the seasonal calendar |
| `category` | varchar(16) | `FRUIT`, `VEGETABLE` or `SALAD`, for the calendar's filter |
| `storage_place` | varchar(16) | `FRIDGE` or `COOL_DARK`; null where the sources disagree |
| `storage_cold_sensitive`, `storage_ethylene_producer`, `storage_ethylene_sensitive` | boolean | Only true where two sources agree |
| `region`, `month_of_year`, `method` | varchar(2), smallint, varchar(32) | In `seasonal_produce_month`: one row per region (`DE`), month 1 to 12 and growing method (`FIELD`, `PROTECTED`, `UNHEATED_GREENHOUSE`, `HEATED_GREENHOUSE`, `STORED`). In season means `FIELD` or `PROTECTED` |

### `soaking_food`

| Column | Type | Meaning |
|---|---|---|
| `catalogue_food_id` | bigint → `catalogue_food` | The primary key: a seed, flake or grain the bread tool puts into a soaker |
| `absorption` | real | Grams of water one gram soaks up; above zero |

### `unbranded_food`

| Column | Type | Meaning |
|---|---|---|
| `catalogue_food_id` | bigint → `catalogue_food` | The primary key: a food that is the same whoever sells it, so the food diary does not suggest scanning it |

## Food diary (`V58`-`V67`)

Values are copied into an entry when it is made, so changing a recipe or a product later leaves the past alone.
`cookpal_user.food_diary` says whether somebody keeps one (null: not asked yet), `cookpal_user.hidden_diary_meals`
which meals it leaves out.

### `diary_entry`, `diary_target` and `diary_food`

| Column | Type | Meaning |
|---|---|---|
| `diary_entry.id` | varchar(36) | Chosen by the device, so an entry made offline can be sent twice |
| `diary_entry.recipe_id`, `catalogue_food_id`, `diary_food_id`, `dish_id` | bigint | Where it came from; set null when that is deleted |
| `diary_entry.open_food_facts_barcode` | varchar(13) | Or the Open Food Facts product it was. No foreign key: the product may be gone from there |
| `diary_entry.piece_count`, `counted_as` | real, varchar(16) | "3 slices", where somebody counted; `amount` then holds the weight of all of them |
| `diary_target.valid_from` | date | The day a target starts on; days before keep theirs |
| `diary_target.breakfast_percent` and the other meals | integer | All four add up to 100, or all are null where the day isn't divided |
| `diary_target.weekend_extra_percent` | integer | How much more Saturday and Sunday get; the other days get less, so the week stays the same |
| `diary_food.owner_user_id` | bigint → `cookpal_user` | Null for a product shared with everybody, once `instance_settings.product_confirmations` households entered the same |
| `diary_food.brand` | varchar(60) | Null where nobody said, or where it is still part of the name |
| `diary_food.catalogue_food_id` | bigint → `catalogue_food` | The food whose values it takes; exactly this or values of its own |
| `diary_food.portion_kind`, `portion_amount` | varchar(16), real | How people usually have it and what one holds; no amount for `PACKAGE`, the whole package, and `WEIGHED`, always different |

### `cooked_dish` and `cooked_dish_ingredient`

| Column | Type | Meaning |
|---|---|---|
| `owner_user_id`, `household_id` | bigint, varchar(36) | Exactly one is set, as for weekplan days. Both cascade |
| `recipe_id`, `title` | bigint, varchar(255) | Exactly one is set. The same recipe may be cooked more than once a day |
| `state` | varchar(16) | `COOKING`, `KEPT` for later or `FINISHED` |
| `finished_on` | date | When somebody first ate from it; null where nobody tracked it while cooking |
| `remembered` | boolean | Kept on purpose for the recipe's next time |
| `pot_id` | bigint → `kitchen_pot` | What it is weighed in; the pot's own weight is taken off |
| `cooked_dish_ingredient.recipe_ingredient_id` | bigint → `ingredient` | The recipe's ingredient it stands for; null for an added one |
| `cooked_dish_ingredient.diary_food_id` | bigint → `diary_food` | The product that was used; null: the ingredient's average values count |
| `cooked_dish_ingredient.open_food_facts_barcode` and the columns after it | | The Open Food Facts product that was used, with its values as they were then; never set together with `diary_food_id` |

A dish has no ingredients of its own when it was cooked as its recipe says. `cooked_dish_part` holds its pots where
more than one was weighed, the first with whatever has no pot of its own; `served_plate` what somebody put on another
member's plate, until that member adds it.

### `open_food_facts_product` and `open_food_facts_release`

Products from [Open Food Facts](https://world.openfoodfacts.org), under the Open Database License (ODbL). The licence
covers a database derived from theirs as a whole, so these stay apart from what people enter here:

- No foreign key, view, index or table holds both, and nothing is copied from here to `diary_food`: no prefilled
  form, no brand suggestions, no check of one against the other.
- What somebody ate or cooked keeps the name and the values of the product they chose. A new ingredient of a dish is
  called like its product, and then is one of that person's ingredients, without any values from here.
- People see two lists and choose. Each list of these products says where they are from.
- Only `OpenFoodFactsStore` reads and writes both tables.

`OpenFoodFactsUpdater` downloads the data and swaps in a new table when its source has a newer file, and empties both
tables when `opencookbook.open-food-facts.enabled` is false, the default. All 3.1 million products take about 660 MB,
and twice that while a newer file is loaded. Both tables are unlogged and left out of backups, since they are
downloaded again.

---

## Cascades in the mapping as well

Every foreign key added in `V21`-`V25` declares its `ON DELETE` rule twice: in the migration, and as
`@OnDelete` on the entity. Integration tests build their schema from the entities (`ddl-auto:
create`), so without the annotation a deletion that relies on a cascade (deleting a recipe that
was passed over, deleting an account with planning profiles) would work in production and fail in
tests, or the other way round.
