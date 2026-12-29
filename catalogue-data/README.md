# catalogue-data

The food catalogue behind cookpal's nutrition estimation, recipe diets and shopping lists, and the
tooling that builds it. Nothing
in this directory is packaged: the apiserver ships only the generated dataset in
`src/main/resources/catalogue/` and imports it into its database when it starts.

This document is meant to be enough to import a new release of the sources, review what the build
decided and write the curation that corrects it - without reading the code first.

- [What the dataset is](#what-the-dataset-is)
- [Layout](#layout)
- [Setup](#setup)
- [Importing a new BLS or FDC release](#importing-a-new-bls-or-fdc-release)
- [How the build decides](#how-the-build-decides)
- [Curation files](#curation-files)
- [Foods of our own](#foods-of-our-own)
- [The build report, topic by topic](#the-build-report-topic-by-topic)
- [Checking the result in the apiserver](#checking-the-result-in-the-apiserver)
- [Gold sets](#gold-sets)
- [Rules for contributors](#rules-for-contributors)

## What the dataset is

A **catalogue** of foods with nutrients per 100 g, drawn from:

- **BLS 4.0** (Bundeslebensmittelschlüssel, Max Rubner-Institut): every food except dishes, and the
  few dishes recipes use as an ingredient (béchamel sauce, mashed potato). German
  and English descriptions, preparations coded in the food code.
- **USDA FoodData Central**: Foundation Foods that duplicate no BLS food; SR Legacy foods only from
  food groups BLS and Foundation Foods lack (herbs and spices) and single foods listed by id. SR
  Legacy and Foundation household measures also give portion weights and densities.
- **Foods of our own** (`curation/foods.yaml`): what recipes use and neither source has, such as mirin,
  harissa or sourdough. See [below](#foods-of-our-own).

Every catalogue food has:

| Field | Meaning |
|---|---|
| `key` | Stable across releases: `bls-<code>`, `fdc-<fdc id>` or `cookpal-<code>`. Curation refers to foods by this key or by the bare source code. |
| `variantOf` | For a prepared food, the key of the unprepared **base** it was prepared from (`bls-K110132` boiled potato → `bls-K110100` potato). Bases have no `variantOf`. |
| `states` | Language-neutral states that change nutrients per 100 g: preparations (`BOILED`, `PAN_FRIED`, …) and processing (`DRIED`, `CANNED`, `SMOKED`, …). See `curation/states.yaml`. |
| `names` | Per language, the first is the display name. **Only bases have names**; a variant is found through its base plus the state words someone types ("gekochte Kartoffeln"). Names are unique per language across the whole catalogue, ignoring case. |
| `nutrients` | Per 100 g, harmonised to the EU labelling definitions (see below), plus `water` as published. |
| `portions` | Weights of count units (`piece`, `slice`, `can`, …) for this food. |
| `densityGPerMl` | For turning volumes into grams. |
| `negligible` | Contributes next to nothing (≤ 5 kcal/100 g): water, salt. A recipe line of it never warns. |
| `aisle` | Where a shop sells it, for sorting a shopping list: `FRUIT_VEG`, `DAIRY_EGGS`, `FROZEN`, … Every food has one. |
| `icon` | The [Fluent Emoji](https://github.com/microsoft/fluentui-emoji) a base shows on shopping tiles, list items and the seasonal calendar; without one the app shows its aisle's. |

Besides the catalogue the dataset ships `units.json`, `states.json` and `lexicons.json` (words for
units and states per language), `non-food.json` (what a food shop sells that is no food: toilet paper,
detergent; for shopping lists, and never a name a food has), one file of **feature facts** per feature
(below) and `manifest.json` with the label, a checksum over all files, the source releases used and
their attribution texts.

**Feature facts** are what one feature knows about a few foods. They stay out of the food records, so
these do not grow a field per feature; each feature's file lists bases by key, and the server imports
it into that feature's own table ([docs/catalogue.md](../docs/catalogue.md#core-food-and-feature-facts)
says where a new attribute goes and how to add one):

| File | Feature | Per food |
|---|---|---|
| `seasonal.json` | Seasonal calendar, seasonal recipe suggestions | `category` (fruit, vegetable, salad), per region (`DE`) the growing methods per month, `storage` |
| `soaking.json` | Bread tool soaker | `absorption`: grams of water a gram soaks up |
| `unbranded.json` | Food diary, while cooking | only its key: it is the same whoever sells it |

**Harmonisation.** BLS already follows Regulation (EU) 1169/2011. FDC is brought to it: available
carbohydrates (by summation, else by difference minus fibre), protein as nitrogen × 6.25, salt from
sodium × 2.5. Energy is recomputed for every food from the macronutrients with the EU factors, the
formula BLS uses, so values from both sources agree. Saturated fat is capped at fat and sugar at
carbohydrates. A food of our own goes through the same formula; erythritol counts as no energy.

## Layout

| Path | Content | In git | Made by |
|---|---|---|---|
| `raw/` | Source downloads, see `SOURCES.md` | no | you, by downloading |
| `sources/` | Extracts of the downloads: only the fields cookpal uses, values unchanged; `provenance.json` records which download each came from | yes | `import_sources.py` - never edit by hand |
| `curation/` | Reference data and corrections to the build's rules | yes | people (and LLMs) |
| `gold/` | Test sets written for the purpose, never from production | yes | people |
| `local/` | `build-report.txt` of the last build; production exports, the production gold set and the gold recipes | **never** | the build; you; `gold-recipes.tsv` by `fetch_gold_recipes.py` |
| `scripts/` | Python tooling (`cookpal_catalogue/` holds the rules) and its tests | yes | |
| `../src/main/resources/catalogue/` | The shipped dataset | yes | `build_dataset.py` - never edit by hand |

`sources/` is committed so that a new release shows up as a reviewable diff of plain CSV.

## Setup

Python is pinned in `.python-version` and managed with pyenv.

```sh
cd catalogue-data
pyenv install --skip-existing "$(cat .python-version)"
"$(pyenv root)/versions/$(cat .python-version)/bin/python" -m venv .venv
.venv/bin/pip install -r requirements.txt
.venv/bin/python -m pytest
```

## Importing a new BLS or FDC release

1. **Download** the release into `raw/` under the publisher's file name (`SOURCES.md` lists names
   and addresses). Older downloads may stay; the newest file of each source is used.
2. **Import:**
   ```sh
   cd catalogue-data/scripts
   ../.venv/bin/python import_sources.py
   ```
   It extracts `sources/` from the downloads, records them in `sources/provenance.json`, builds the
   dataset into `src/main/resources/catalogue/` and writes `local/build-report.txt`.
   (`build_dataset.py` does only the build, for when only curation changed.)
3. **Read the diffs** of `sources/` (what the publisher changed) and of the dataset.
4. **Review the report** (`local/build-report.txt`) topic by topic, as described
   [below](#the-build-report-topic-by-topic), and correct what is wrong in `curation/`. Rebuild with
   `build_dataset.py` after each change. Start with *stale curation*: it lists corrections that no
   longer apply because the release renamed or removed a food.
5. **Bump the label** in `curation/dataset.yaml` (`2026.1` → `2026.2`). The label is the
   human-readable version of *this* dataset, shown to administrators; the manifest's checksum
   identifies the exact content. Change it whenever sources or curation change.
6. **Check** in the apiserver, see [below](#checking-the-result-in-the-apiserver).
7. **Update attribution** if a source's release or license text changed: `ATTRIBUTION.md`, and the
   texts in `scripts/cookpal_catalogue/dataset.py` that end up in the manifest.

A new release needs no curation to build: every decision is taken by a rule that works on the
structure of the sources. Curation only corrects individual decisions, and stale corrections are
reported and ignored rather than breaking the build. The build stops only where shipping would be
wrong: when the energy recomputation no longer reproduces BLS (the source changed its formula;
`scripts/cookpal_catalogue/nutrients.py` must follow), or when curation contradicts itself (one name
given to two foods).

When an apiserver with the new dataset starts, it imports it once (per checksum): dataset foods are
updated by key, foods the release no longer has are *retired* (kept, as ingredients may link to
them), and names administrators added are kept unless the release gives them to another food.

## How the build decides

The build runs these steps (`scripts/cookpal_catalogue/catalogue/`):

1. **Inclusion.** BLS groups in `inclusion.yaml` `excludedGroups` (`X`, `Y`: dishes) are left out;
   `include`/`exclude` override single codes. FDC Foundation Foods minus `excludedCategories`, SR
   Legacy foods of `srLegacyCategories`, plus single FDC ids under `include`, minus `exclude`. Foods
   lacking protein, fat or carbohydrates are left out.
2. **States.** Processing states from state words in the descriptions (`lexicon/<lang>.yaml`).
   Preparation from BLS code position 6 for purely numeric codes (`0` unprepared, `3` boiled, `4`
   steamed/braised, `5` stewed, `6` baked, `7` grilled, `8` pan-fried, `9` deep-fried), otherwise
   from preparation words. See `SOURCES.md` for what the code means. Dishes (`X`, `Y`) get no state:
   their codes number recipes and their descriptions name ingredients ("aus Pulver und Milch").
3. **Families and variants.** BLS codes sharing their first five characters form a family. A
   prepared food becomes a variant of: the food `families.yaml` `attach` names; else its family's
   only unprepared food; else the unprepared food whose name equals its own without preparation
   words; else it stays a base of its own. Foods under `families.yaml` `bases` are bases even though
   prepared (bought that way), and their family's other preparations become their variants.
4. **FDC duplicates.** An FDC food duplicates a BLS food when their English descriptions share the
   naming words (after `fdc-vocabulary.yaml` maps American to British words) and their energy agrees
   within a tolerance. Duplicates are left out; `fdc-duplicates.yaml` corrects single decisions.
5. **Foods of our own** from `foods.yaml`: the median of their published values, or the mean of the
   foods they are mixed from. One mixed from a food the sources no longer have is stale and left out.
6. **Names**, for bases only:
   - Curated names in `names/*.yaml` replace a food's derived names.
   - Otherwise names are derived from the descriptions, the sources' and, for languages no source is
     published in, those in `descriptions/<lang>.yaml`: preparation words taken out; a leading
     slash list gives one name per alternative ("Dorsch/Kabeljau"); a bracketed word sharing the
     first or last four letters of a word of the name is a synonym ("Lachs geräuchert
     (Räucherlachs)").
   - A derived name two foods share belongs to neither; a food left without a name gets its full
     description, with the source code appended if even that is taken. An FDC food without a German
     description gets its English names in German too.
   - `synonyms/*.yaml` adds everyday names after whatever names a food has; a derived name another
     food has as a curated name or synonym is dropped.
7. **Portions and densities** from FDC household measures of the food or its FDC duplicate, then
   `portions.yaml` and `properties.yaml` on top. **Negligible** when energy ≤ 5 kcal/100 g, unless
   `properties.yaml` says otherwise.
8. **Diet class** (`VEGAN`, `VEGETARIAN`, `MEAT`) from the BLS group letter in `diet-classes.yaml`
   `groupDefaults`; variants take their base's. A name matching a `reviewPatterns` entry stricter
   than its group is **nominated**, never classified, and an unanswered nomination **fails the
   build**: patterns misfire too often to decide ("Wildreis", "Collards", "Erdnussbutter",
   "Honigmelone", "alkoholfrei", "Vegetarische Bratwurst"). `overrides` is the only thing that
   settles a food; groups without a default (`Q`), all FDC foods and all foods of our own are listed
   there in full.
9. **Aisle** from, in this order: `aisles.yaml` `overrides`; a processing state in `stateDefaults`
   (canned goods are shelved with the cans); a word in the source description in
   `sourceNamePatterns` ("tiefgefroren", "-saft"; unlike diet patterns these may decide, since they
   describe how the product is sold); the BLS subgroup, the code's first two characters, in
   `subgroupDefaults`. The group letter alone is too coarse: `E` holds eggs and pasta, `Q` oils and
   butter. Variants take their base's aisle unless one of the first three moves them. A base none of
   these places **fails the build**; all FDC foods and foods of our own are listed under
   `overrides`.
10. **Icons** from `food-icons.yaml`: bases only, each icon one of `fluent-icons.txt` or `own-icons.txt`.
   `non-food.yaml` is checked last: a name that is also a food's fails the build.
11. **Feature facts** (`feature_facts.py`) from the files under [Feature facts](#feature-facts), for
   bases only: a fact given to a variant fails the build, one for a key the catalogue lacks is stale.
   Region files must agree on a food's category, and storage is only kept for foods with a season, as
   the seasonal calendar is what shows it.

## Curation files

All curation is keyed by source codes or catalogue keys, so it keeps working with later releases as
long as the publisher keeps the codes; entries for codes a release no longer has are reported as
stale and ignored. A key listed twice in a file fails the build. Curation files are written by people -
nothing generates or updates them. Each file is short because it only lists **exceptions to rules**; the
rules decide the other thousands of foods.

### Reference data (independent of releases)

| File | Content | Format |
|---|---|---|
| `units.yaml` | Language-neutral units and how to turn them into grams | `key: {kind: MASS, grams: 1}`; `VOLUME` with `millilitres`; `COUNT` (weight from the food's portion; `sizeOf` + `factor` for a scaled variant: `piece-small: {kind: COUNT, sizeOf: piece, factor: 0.7}`; containers whose size hardly varies may state `typicalGrams` or `typicalMillilitres`, used for foods without a portion of their own: `can: {kind: COUNT, typicalGrams: 400}`; `packaging: true` marks what a food is sold in, so a size a line states beside it is one package's, "3 (8 oz) packages", while beside other units it is all pieces'); `PINCH` with fixed `grams`; `VAGUE` |
| `states.yaml` | States and their kind | `BOILED: {kind: PREPARATION}`; `unprepared: true` for `RAW` |
| `lexicon/<lang>.yaml` | The words one language writes ingredients and descriptions with, see [below](#lexicon-keys) | `units: {tablespoon: [EL, Esslöffel]}` |
| `fdc-vocabulary.yaml` | American → British words (`eggplant: aubergine`), implied words (`egg: chicken`), phrases that name nothing (`year round average`) | used by the FDC duplicate rule |
| `fluent-icons.txt` | Every Fluent Emoji icon name, Flat style, at commit `1ffb34c7` | one name per line |
| `own-icons.txt` | CookPal's own icons for produce Fluent has none of; the app bundles them from `assets/own-icons` | one name per line, no Fluent name |

#### Lexicon keys

The matcher stems state and description words, so they need base forms only; they count in their own
language. The unit words and those that join a line count in lines of any language.

| Key | What it lists | Example |
|---|---|---|
| `units` | Words for every unit, covering every unit string the app and the recipe importers produce | `{tablespoon: [EL, Esslöffel]}` |
| `commonUnits` | Units offered first where one is chosen, in this order; the others follow by name. What published recipes in the language use most | `[gram, tablespoon]` |
| `states` | Words for every state | `{DRIED: [getrocknet]}` |
| `descriptions` | Words saying how a food is cut, served or used. A description a food's name lacks is not held against it; one it shares still counts for it. Only words that never tell two catalogue foods apart, so not "frisch" or "gemahlen" | `[gehackt, lauwarm, Form]` |
| `sparingUses` | Phrases for ingredients used only a little | `[für die Form]` |
| `preparationContext` | Phrases in a source's descriptions that describe a preparation without being one; build only | `[ohne Fett]` |
| `inflections` | Endings an adjective takes in a description, so that "gekochte" is "gekocht"; build only | `["", e, er]` |
| `connectors` | Words between amount, unit and name | `[de, "d'"]`: "200 g de farine" names "farine" |
| `numbers` | Number words a line may start with | `{une: 1}`: "une gousse d'ail" |
| `rangeWords` | Words joining the ends of a range; a language that lists the word under `perPieceWords` reads it as that | `[à]`: "2 à 3 oignons" |
| `alternativeWords` | Words starting an alternative, which goes to the note if it has its own amount or stands in brackets or after a comma | `[or]`: "1 cup cheddar or 1 cup jack cheese", "dill (or parsley)" |
| `additionWords` | Words adding an amount in the same unit, or starting a note | `[plus]`: "1/4 c. plus 1/2 c.", "plus extra to serve" |
| `perPieceWords` | Words saying a stated size is one piece's, as it is beside packaging; any other size is all pieces' ("2 sweet potatoes (about 1 kg)") | `[each]`: "2 salmon fillets (5 oz each)" |

A new language needs a lexicon file, which enables it, and names for every food: names derived from a
description in the language (`descriptions/<lang>.yaml` where no source has one), or curated in `names/`,
plus everyday words in `synonyms/`, and names for every item in `non-food.yaml`. What the
apiserver needs besides is in [`docs/languages.md`](../docs/languages.md).

### Corrections to single decisions

| File | When to add an entry | Format |
|---|---|---|
| `inclusion.yaml` | A dish recipes use as an ingredient (`include`), or a ready-made product no recipe lists (`exclude`) | codes / FDC ids with a comment naming the food |
| `families.yaml` | *prepared food without an unprepared base* or a wrong *variant linked by name* | `attach: {T420132: T422100}` (prepared code → base code); `bases: [G860192]` |
| `fdc-duplicates.yaml` | *FDC food decided by rule* got it wrong | `<fdc id>: <BLS code>` or `<fdc id>: new`, with a comment: `# <description> (rule: <what the rule said>)` |
| `names/bls.yaml`, `names/fdc.yaml`, `names/cookpal.yaml` | A food's derived names are poor, misspelled, or missing (every new FDC food needs German names, every food of our own needs names in all languages) | `bls-K110100: {de: [Kartoffel geschält], en: [Potato peeled]}` - replaces all derived names; first per language is shown. Quote names containing commas. |
| `descriptions/<lang>.yaml` | Every base without curated names, in a language no source is published in. Written like a source description, so that names derive from it the same way: preparation words, slash lists and bracketed synonyms work as above | `bls-G620100: Carotte` |
| `synonyms/*.yaml` | People write a food differently than its name ("Butter" for "Süßrahmbutter", "Möhre" for "Karotte") | same format; added, never shown first, except that a shopping tile shows a food's first synonym (list the display name first where it is the shop word). List a form only if it is irregular (`Eier`) or another word - plurals, inflections and typos are the matcher's job. A synonym belongs to the food most recipes mean by it. |
| `portions.yaml` | A food recipes count in pieces, slices, packs or cubes has no weight for that unit; a container holds something else than its typical size (a drained can); an FDC weight follows US packaging where German recipes assume another | `bls-G480100: {piece: {grams: 150}}` (estimated) or `{piece: {grams: 110, fdc: 123456}}` (taken from an FDC measure) |
| `properties.yaml` | A food measured by spoon or cup has no density (a volume is then weighed as water), or density or negligibility is wrong | `bls-C133000: {density: 0.37}`, `bls-R111000: {negligible: true}` |
| `diet-classes.yaml` | The build stopped on a food nobody has classified, or a class is wrong | `overrides: {bls-R468000: MEAT}` with a comment naming the food. Answer **every** food the build listed; it will not ship a guess |
| `aisles.yaml` | The build stopped on a food without an aisle, or a food is shelved elsewhere than its subgroup (sugar is baking, honey is not) | `overrides: {bls-S111000: BAKING}` with a comment naming the food |
| `food-icons.yaml` | A base shows its aisle's icon where the app shows the food (shopping tiles and list, seasonal calendar), but another fits | `bls-G620100: carrot  # Karotte`. After adding an icon, run `npm run shopping-icons:sync` in the app: it takes the names from this checkout, and the next Metro start renders them |
| `non-food.yaml` | Something bought in food shops that is no food. Names are also found inside longer typed names ("Trockenshampoo"), so list no bare word that starts, ends or is a word of foods people type ("Creme", "Pads"), unless the catalogue knows those foods whole | `toilet-paper: {aisle: HOUSEHOLD, icon: roll_of_paper, de: [...], en: [...]}` |
| `dataset.yaml` | Every release of this dataset | `label: "2026.4"` |

### Feature facts

Unlike the files above these are not exceptions to rules but reference data. Each feeds one feature's
dataset file (see [What the dataset is](#what-the-dataset-is)); a new one follows the checklist in
[docs/catalogue.md](../docs/catalogue.md#adding-feature-facts).

| File | Content | Format |
|---|---|---|
| `seasons-<region>.yaml` | When a fruit or vegetable comes from the region's fields, covers, greenhouses or stores, from several seasonal calendars of the region: a month is listed when at least two show it, with the methods at least two name. Every region file must give a food the same category | `bls-F110100: {category: FRUIT, months: {8: [FIELD]}}` |
| `storage.yaml` | Where a food keeps at home and how it behaves with ethylene, as common storage advice agrees on it. Only for foods with a season | `bls-G561100: {place: COOL_DARK, coldSensitive: true, ethyleneProducer: true}` |
| `soaking.yaml` | Grams of water a gram of seeds, flakes or grist soaks up in a soaker: the median of what baking references give | `bls-H410100: {absorption: 1.5}` |
| `shopping-tiles.yaml` | Bases a shopping list offers as a tile to tap. A tile is named with the food's first everyday synonym per language (`synonyms/everyday.yaml`), else its display name | `- bls-G620100  # Karotte` |
| `unbranded.yaml` | Bases that are the same whoever sells them (fresh fruit and vegetables, plain meat and fish, eggs, butter, oil, flour, sugar, spices), so the food diary does not suggest scanning them. By BLS subgroup, only what is raw where a subgroup mixes, plus single foods. When unsure, leave a food out | `rawOf: [G4]`, `- bls-R111000  # Speisesalz` |

### Foods of our own

`foods.yaml` holds foods recipes use and neither BLS nor FDC has. Add one in this order:

1. Search both sources first, with other words too (`find_foods.py`, and `sources/fdc/foods.csv` for SR
   Legacy foods that are not included). A source food needs only names and an `inclusion.yaml` entry.
   Look in the report whether *derived name dropped* shows that an existing food had the name.
2. Give its composition, one of:
   - `nutrients`: values published for the food, per 100 g and in EU terms (available carbohydrates, salt).
     List each publication's value, or the median of many product labels; the build ships the median.
     At least protein, fat and carbohydrates; water only if published, else it is what the rest leaves.
   - `mixture`: catalogue keys with parts by weight, where the shares are known (a starter fed with equal
     weights of flour and water, a spice mix).
3. Describe it like any food under its key `cookpal-<code>`: names in every language in
   `names/cookpal.yaml`, diet class, aisle, and where useful icon, density, portions and negligibility.

```yaml
rice-vinegar:
  nutrients: {protein: 0, fat: 0, carbohydrates: 0, organicAcids: 4.2}
poolish:                # a pre-ferment of equal weights of flour and water
  mixture: {bls-C214200: 1, bls-N110000: 1}
```

To find keys, search the built catalogue:

```sh
cd catalogue-data/scripts
../.venv/bin/python find_foods.py kartoffel geschält
../.venv/bin/python find_foods.py --file terms.txt      # one search per line
```

## The build report, topic by topic

`local/build-report.txt` groups the build's decisions by topic. For each topic: what to check, and
where to correct it.

| Topic | What to check | Corrected in |
|---|---|---|
| `summary` | Counts of foods, new FDC foods, portions and densities. Large jumps against the previous release deserve a look at the `sources/` diff. | - |
| `stale curation in <file> (ignored)` | A correction refers to a code the release no longer has. Find the food under its new code (`find_foods.py`) and move the entry, or delete it. | the file named |
| `FDC food decided by rule` | Every FDC food with "duplicates X" or "new". Check that "duplicates" names the same food (not parsley root for parsley leaf) and that "new" really has no BLS counterpart. | `fdc-duplicates.yaml`; recurring word differences in `fdc-vocabulary.yaml` |
| `variant linked by name` | The prepared food really is a preparation of that base. | `families.yaml` `attach` |
| `prepared food without an unprepared base (kept as a food of its own)` | Bought prepared (fine as is), or its base exists under another code (`attach`). | `families.yaml` |
| `preparation in code but not in name` | Informational: the code says prepared, the name does not. Wrong only if the food is clearly unprepared. | `families.yaml` `bases` |
| `derived name dropped` | Two foods derived the same name, or a curated name took it. The everyday word should belong to one of them. A newly added food that takes another's name is often the same food twice. | `synonyms/` (give it to the right food) or `names/` |
| `full description used as name` | The food had no usable name left. | `names/` |
| `no de name, other language used` | A new FDC food without German names. **Every one should get German names.** | `names/fdc.yaml` |
| `synonyms of a variant ignored` | Names belong to bases; the food became a variant. | move the synonyms to its base |
| `excluded, incomplete nutrients` | Informational. Include only if a later release fills the values. | - |
| `implausible density from FDC portions (ignored)` | Densities outside 0.2 to 2.0 g/ml; leafy herbs are legitimately light. | `properties.yaml` if a real density is known |
| `food without a diet class (no group default, no override)` | **Stops the build.** A food of a group with no default (`Q`), or an FDC food. Classify each in `overrides`. | `diet-classes.yaml` |
| `diet class nominated for review (name disagrees with group)` | **Stops the build.** The name reads stricter than the group. Decide whether the name or the group is right (both happen) and write the answer down, even when it only confirms the group. | `diet-classes.yaml` |
| `diet class overridden against its group` | Informational: every food curation classifies away from its group. A jump in these after a release means the group defaults no longer fit. | `diet-classes.yaml` |
| `names alike to the matcher, differing in energy` | Foods whose names differ only in numbers or bracketed words ("Gouda 30 % Fett", "Gouda 48 % Fett"). The matcher tells them apart when a typed name says the detail; a name that does not ("Gouda") gets one of them arbitrarily. Where recipes commonly write the plain name, give it to the food most recipes mean. | `synonyms/` |

After the build report, check the names that matter most in practice: search the everyday
ingredients recipes use (`find_foods.py`) and make sure each is reachable by its everyday word in
every language, adding `synonyms/` where not. The matcher tests below measure exactly that.

## Checking the result in the apiserver

From the repository root (Java 25, see the main README):

```sh
# the dataset itself: checksum, unique names, display names, plausible nutrients, known units and states
mvn test -DskipAdminUi -Dtest=ShippedDatasetIntegrityTest
# matching and the whole estimate, on the gold sets
mvn test -DskipAdminUi -Dtest='CatalogueMatcher*Test,NutritionCalculatorGoldRecipesTest,PublishedRecipesTest'
# everything
mvn test -DskipAdminUi
```

- `CatalogueMatcherReferenceSetTest` fails when silent-link precision or coverage on
  `gold/names-reference.tsv` drops below its floor. Its output lists every miss: a missing synonym,
  a wrong synonym, or a matcher weakness.
- `NutritionCalculatorGoldRecipesTest` fails when the median error per serving on `local/gold-recipes.tsv`
  rises above its ceiling. Recipes missing by more than half list the lines that contributed nothing
  - usually a missing portion weight or an unlinked ingredient. A recipe far above its reference
  often means a synonym on the wrong food (dry beans where recipes mean canned ones).
- `PublishedRecipesTest` cooks `gold/recipes-published.tsv` as users would: each recipe for a user of its
  language, and all recipes together for users of every language, in several orders. It fails when a
  language links a larger share of its lines wrongly, misses more, or cannot weigh more linked lines than
  the ceiling (the same share for every language), or when a user cooking from every language gets other
  foods than single-language users. It writes `local/published-recipes-report.txt` with every miss, every
  line that is not weighed and each recipe's energy next to the one its site states.
- When names changed a lot, refit the matcher's weights:
  `mvn test -DskipAdminUi -Pcalibrate-matcher` rewrites `src/main/resources/catalogue/matcher-weights.json`
  only if the new weights do at least as well on the gold sets. After changing matching logic or
  weights, bump `CatalogueMatcher.VERSION`.
- With a production gold set in `local/`, `mvn verify -DskipAdminUi -Pproduction-gold` also checks the
  release criteria on it: at least 97 % of silent links right, at least 90 % of names linked.

Floors and ceilings in these tests are the last measured results; they may only move towards better.

## Gold sets

| File | Content | Format |
|---|---|---|
| `gold/names-reference.tsv` | Ingredient names as recipes write them - plurals, adjectives, state words, compounds, typos, English - with the catalogue foods they mean, and traps where nothing fits ("Salz und Pfeffer") | `name<TAB>language<TAB>keys` with alternatives separated by `\|`, or `-` when no food fits |
| `gold/recipes-published.tsv` | 40 recipes per language from German, Austrian, Swiss, British, American, Australian and French recipe sites, drawn at random from their listing pages: only the ingredient lines as the sites list them, each labelled with the foods it may mean. A food the catalogue lacks is `-`; a close food counts where a cook would pick it (a bread roll for a hot dog bun) | `recipe<TAB>id<TAB>language<TAB>servings<TAB>kcal<TAB>source` and `line<TAB>recipe id<TAB>line<TAB>keys` rows, keys as in the reference set, kcal as the site states it per serving or `-` |
| `local/gold-recipes.tsv` | 40 everyday recipes with Chefkoch's energy per serving, written by `scripts/fetch_gold_recipes.py` (only servings, the reference value and each line's amount, unit and name). **Never committed:** Chefkoch's data; the test skips itself without it. | `recipe<TAB>id<TAB>servings<TAB>kcal` and `line<TAB>recipe id<TAB>amount<TAB>unit<TAB>name` rows |
| `local/names-production.tsv` | Names users of an instance wrote, with how often, labelled like the reference set. **Never committed.** | as the reference set, plus a fourth column: occurrences |

**Writing the production set.** In the admin panel, *Unmatched names* → *Export names* downloads
`names-production.tsv` with every name used in a recipe of that instance, most frequent first. Its
third column holds the foods owners or administrators linked the name to (check them, people err
too), `-` where they excluded it, and `?` where nobody decided. Replace every `?` with the right keys
(`find_foods.py`) or `-`; the tests refuse a set with a `?` left. Save it as `local/names-production.tsv`.

When a release renames foods, the reference set's keys may go stale;
`CatalogueMatcherReferenceSetTest` names every unknown key. Relabel them with `find_foods.py`.

The reference set is written by the same hands as `synonyms/`, so it tends to flatter the matcher;
the production set is the honest measure.

## After a release reaches an instance

The apiserver imports the release on its next start and rebuilds the matcher's index. From then on
new ingredients are linked with the new catalogue. Existing ingredients keep their links until an
administrator relinks them, in the admin panel:

- **Relinking**: preview a run over a scope - *Matched by an older matcher* after `CatalogueMatcher.VERSION`
  was bumped, *Matched to retired foods* after a release dropped foods, *Matched below a confidence*
  or *Never matched or unlinked* to work through the uncertain rest. Accept or reject proposals (a
  rejection "remembered" becomes a name rule), apply, and revert a run that went wrong. Links owners
  or administrators made are never in scope.
- **Unmatched names**: the names not linked silently, with the matcher's three most likely foods.
  Add a name to a food (then preview a run to link the existing ingredients), mark a name as no food, or
  link a single user's ingredient where a name means different things to different users. The
  coverage report runs the calculator over every recipe and names the most common warnings.
- **User corrections**: names users linked to another food than the matcher suggests, or excluded,
  the most common first. Adopt one as a name of that food or as a name that is no food.
- **Name rules**: the remembered decisions, which automatic linking and every run follow.

What an instance teaches this way stays in its database. Carry recurring lessons - names added,
foods rejected for a name - into `curation/` for the next release.

## Rules for contributors

- **Never estimate nutrient values.** They come from the sources, or for
  [foods of our own](#foods-of-our-own) from published values. Curation may add names,
  synonyms, translations, portion weights (marked estimated), densities and corrections to rule
  decisions.
- **Never edit `sources/` or the shipped dataset by hand**; change curation or rules and rebuild.
- **Production data stays in `local/`.** It tests matching; it never decides which foods exist and
  never enters git.
- **Prefer a rule to a list.** When the report shows the same kind of mistake many times, change the
  rule in `scripts/cookpal_catalogue/` (with a test in `scripts/tests/`) rather than adding dozens of
  corrections. Rules must work on the structure of the sources, not on today's release.
- **Keep comments in curation files**: each entry says which food it is and why it is there, so the
  next release's reviewer can judge whether it still applies.
- Run `../.venv/bin/python -m pytest` after changing rules, and the apiserver checks above after
  every rebuild.
