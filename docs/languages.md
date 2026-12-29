# Languages

The server's languages are the food catalogue's: the `languages` of
`src/main/resources/catalogue/manifest.json`. A user gets one of them (`UserLanguages`): the account's
language, else the one the current request asks for, else English. Mails, food names, ingredient
matching, suggestions and parsing all follow it.

The account's language is chosen in the app's settings (`PUT /users/self/language`) and every device
follows it. Sign-up, sign-in and token renewal only fill it in from `Accept-Language` while the account
has none; apps up to API level 2 still change it that way. A request without an API level counts as the
newest level, so apps from before API levels no longer change it. The app takes the account's language over
only when it changed since the device last saw it, so a new device keeps its own until the owner picks one.

Adding a language is a data change. No code names a language, apart from English as the default and the
"ca." an ingredient line may write before an amount after its name ("Mehl, ca. 200 g").

## What each language has

| File | What it holds |
|---|---|
| Catalogue (built in [`catalogue-data/`](../catalogue-data/README.md)) | Food names and synonyms, the lexicon (unit, state and description words, sparing uses, how an ingredient line writes numbers, ranges, alternatives, additions, "of" and a size per piece), non-food names. The recipe editor offers the lexicon's unit words. |
| `src/main/resources/languages/xx/text-analysis.json` | How the matcher reads the language: Lucene stopwords, stemmers, word filters, loanword languages |
| `src/main/resources/languages/xx/recipe-text.json` | Words the recipe text reader knows: headings, greetings, calls to action, nutrient words |
| `src/main/resources/languages/xx/voice-model.json` | The Vosk model the app understands spoken commands with: its name at `opencookbook.voiceModels.sourceUrl` and its checksum. The server downloads it on start and hands it to signed-in apps, which ask for the language only. Phones keep the model they have, so both the old and a newer one have to know every word in `voiceControl` of the app's language file, which also names the download size. |
| `src/main/resources/languages/xx/product-countries.json` | The countries whose products a search of Open Food Facts lists first, by the names Open Food Facts gives them (`countries` in its data) |
| `src/main/resources/i18n/mail_xx.properties` | Mail texts; English is the base bundle `mail.properties` |
| `extraction/lexicons/xx.json` in the ML subsystem | Headings, units, servings and time words the recipe scan reads; a scan in a language without it is refused |

`LanguageFilesTest` fails when a catalogue language lacks a file or a folder has no catalogue language;
`MailBundlesTest` when a mail bundle lacks a key. `MadeUpLanguageTest` adds a language from test data only
and checks that it is matched and read like the shipped ones.

### text-analysis.json

```json
{
  "stopwords": { "words": "org/apache/lucene/analysis/snowball/german_stop.txt,languages/de/stopwords.txt", "format": "snowball" },
  "stemmers": [[{ "name": "germanLightStem" }], [{ "name": "germanMinimalStem" }]],
  "wordFilters": [],
  "loanwordsFrom": ["en"]
}
```

- `stopwords`: the parameters of Lucene's stop filter. Lucene ships stopword lists for many languages;
  a file of the language's own adds words recipes write that name nothing. Without `words`, Lucene's
  English list.
- `stemmers`: chains of Lucene token filters by their names, each giving one stem of a word. Several
  chains give a word several stems (a light stemmer for inflections, a minimal one for plurals). None
  compares words as written.
- `wordFilters`: Lucene token filters for each word as written, before apostrophes are removed, such
  as `elision` for "l'huile".
- `loanwordsFrom`: languages whose words this one builds compounds with ("Burgerbrötchen"). Their
  words may be compound parts; only the language's own words count as evidence that a text is in it.

### recipe-text.json

Every language has the same kinds of words (`LanguageFilesTest` compares them with English). Entries
are case-insensitive regular expressions; an apostrophe matches both apostrophes. A caption may be in
any language, so the reader knows the words of all of them at once.

## How matching uses them

Every language reads a typed name on its own: its stopwords, unit and state words, stems and compound
dictionary. Only the languages that know most of the typed words search, each its own names with its
own candidate slots, so "Puten Steak" finds no French steak and "grüne" no misspelt French "prune".
Their candidates compete in one ranking, keeping the best name per food, so a recipe in several
languages is matched line by line.

A typed word names another food only where it alone is a food's name in one of those languages:
"steak" in "Hüftsteak" does not count against "Rind Hüfte", although French has a food named "steak".
A word in a catalogue name counts as a food word where it names a food in any language.

Where two languages explain a text equally well, the account's language wins, and the margin between
them keeps the link from being silent.

## Adding a language

1. In `catalogue-data/`: a lexicon, names for the foods, synonyms, non-food names, and gold rows in the
   language. Rebuild the dataset; its manifest then lists the language.
2. `languages/xx/text-analysis.json`, `languages/xx/recipe-text.json`, `i18n/mail_xx.properties` and the
   ML subsystem's `extraction/lexicons/xx.json`.
3. Run the matcher tests and the calibration (see [catalogue-data](../catalogue-data/README.md)); every
   language must meet the same floors.
4. Relink existing ingredients from the admin UI (Relinking, scope "Everything matched"), so that links
   made before the language existed are proposed again.
