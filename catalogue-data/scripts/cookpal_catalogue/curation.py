"""Reads and shape-validates curation/; references are checked at build time."""

from dataclasses import dataclass, field
from pathlib import Path

from cookpal_catalogue import yaml_files

FDC_NEW = "new"

# Ordered from least to most restrictive; a recipe takes the class of its strictest ingredient.
DIET_CLASSES = ("VEGAN", "VEGETARIAN", "MEAT")

# Where a shop sells something, in the order a shop is usually walked.
AISLES = ("FRUIT_VEG", "BREAD_BAKERY", "DAIRY_EGGS", "MEAT_FISH", "DELI", "FROZEN", "PASTA_RICE_GRAINS", "BAKING",
          "CANNED_JARS", "OILS_SPICES_SAUCES", "SWEETS_SNACKS", "BEVERAGES", "HOUSEHOLD", "DRUGSTORE", "OTHER")

# What the seasonal calendar groups foods by.
SEASON_CATEGORIES = ("FRUIT", "VEGETABLE", "SALAD")

# How a food is grown or kept in a month, from least to most climate impact.
GROWING_METHODS = ("FIELD", "PROTECTED", "UNHEATED_GREENHOUSE", "HEATED_GREENHOUSE", "STORED")

STORAGE_PLACES = ("FRIDGE", "COOL_DARK")


class InvalidCuration(ValueError):
    pass


@dataclass(frozen=True)
class SourceInclusion:
    excluded_groups: frozenset[str]
    include: frozenset[str]
    exclude: frozenset[str]
    # FDC only: SR Legacy food groups that BLS and Foundation Foods lack, taken in whole.
    sr_legacy_groups: frozenset[str] = frozenset()


@dataclass(frozen=True)
class Families:
    # A food listed here is a variant of the given base, wherever its code puts it.
    attach: dict[str, str]
    # A family without an unprepared entry names its base here.
    bases: frozenset[str]


@dataclass(frozen=True)
class CuratedPortion:
    unit: str
    grams: float
    origin: str
    fdc_id: int | None = None


@dataclass(frozen=True)
class Properties:
    """Corrections to a food's physical properties; None leaves the rule's value."""
    density_g_per_ml: float | None = None
    negligible: bool | None = None


@dataclass(frozen=True)
class DietClasses:
    """
    Which foods are animal.

    The BLS group letter decides; `review_patterns` only nominate a food whose name disagrees with
    its group, and `overrides` are the only thing that settles one. See catalogue/diets.py for why
    a pattern is never allowed to decide on its own.
    """
    # BLS group letter -> class. A group left out has no default, so each of its foods needs an override.
    group_defaults: dict[str, str]
    # Class -> regular expression over the source description.
    review_patterns: dict[str, str]
    overrides: dict[str, str]


@dataclass(frozen=True)
class Aisles:
    """Where a food is sold. See catalogue/aisles.py."""
    # Two-character BLS subgroup -> aisle. A subgroup left out has no default.
    subgroup_defaults: dict[str, str]
    # A processing state that moves a food to another aisle, whatever its group ("CANNED").
    state_defaults: dict[str, str]
    # Aisle -> regular expression over the source description, for words naming how a product is sold.
    source_name_patterns: dict[str, str]
    overrides: dict[str, str]


@dataclass(frozen=True)
class NonFood:
    """Something bought in a food shop that is no food: toilet paper, detergent. Shopping lists only."""
    key: str
    aisle: str
    icon: str | None
    names: dict[str, list[str]]


@dataclass(frozen=True)
class Season:
    """When a food comes from German fields, covers, greenhouses or stores; see curation/seasons-*.yaml."""
    category: str
    # Month 1..12 -> growing methods
    months: dict[int, tuple[str, ...]]


@dataclass(frozen=True)
class Storage:
    """How a food keeps at home; see curation/storage.yaml. None or False means the advice did not agree."""
    place: str | None
    cold_sensitive: bool
    ethylene_producer: bool
    ethylene_sensitive: bool


@dataclass(frozen=True)
class FdcVocabulary:
    """How the FDC duplicate rule reads FDC's American English in the BLS's British English."""
    synonyms: dict[str, str]
    # An FDC word that implies another the BLS spells out: an unqualified "egg" is a chicken egg.
    implied: dict[str, str]
    # Phrases that say nothing about a food ("year round average").
    ignored_phrases: tuple[str, ...]


@dataclass(frozen=True)
class OwnFood:
    """A food no source has; see curation/foods.yaml. Holds either published values or the parts it is mixed from."""
    states: tuple[str, ...]
    # Nutrient -> the published values per 100 g
    values: dict[str, tuple[float, ...]]
    # Catalogue key -> parts by weight
    mixture: dict[str, float]


@dataclass(frozen=True)
class Unbranded:
    """Which foods are the same whoever sells them."""
    # Two-character BLS subgroups of which every food counts.
    all_of: frozenset[str] = frozenset()
    # Two-character BLS subgroups of which only raw foods count.
    raw_of: frozenset[str] = frozenset()
    # Words in a source name of raw foods that do not count after all.
    unless_named: str = r"(?!)"
    # Catalogue keys of bases that count whatever their subgroup.
    foods: frozenset[str] = frozenset()


@dataclass(frozen=True)
class Curation:
    label: str
    bls: SourceInclusion
    fdc: SourceInclusion
    families: Families
    # Corrections to the FDC duplicate rule: FDC id -> BLS code, or "new".
    fdc_duplicates: dict[int, str]
    fdc_vocabulary: FdcVocabulary
    # Names that replace a food's derived names; the first per language is shown.
    names: dict[str, dict[str, list[str]]]
    portions: dict[str, list[CuratedPortion]]
    diet_classes: DietClasses
    properties: dict[str, Properties] = field(default_factory=dict)
    # Everyday names added to a food's other names ("Kartoffel" for "Kartoffel geschält"), never shown first.
    synonyms: dict[str, dict[str, list[str]]] = field(default_factory=dict)
    # Language -> catalogue key -> description, for languages no source is published in; names derive from it.
    descriptions: dict[str, dict[str, str]] = field(default_factory=dict)
    aisles: Aisles = field(default_factory=lambda: Aisles({}, {}, {}, {}))
    # Catalogue keys of the bases a shopping list offers as a tile.
    shopping_tiles: frozenset[str] = frozenset()
    # Catalogue key of a base -> the icon it shows.
    food_icons: dict[str, str] = field(default_factory=dict)
    non_food: tuple[NonFood, ...] = ()
    # Region ("DE") -> catalogue key -> season.
    seasons: dict[str, dict[str, Season]] = field(default_factory=dict)
    storage: dict[str, Storage] = field(default_factory=dict)
    # Catalogue key -> grams of water a gram soaks up in a soaker.
    soaking: dict[str, float] = field(default_factory=dict)
    unbranded: Unbranded = Unbranded()
    # Code of a food of our own -> what it is made of
    own_foods: dict[str, OwnFood] = field(default_factory=dict)


def load(curation: Path) -> Curation:
    inclusion = yaml_files.read(curation / "inclusion.yaml")
    return Curation(
        label=str(yaml_files.read(curation / "dataset.yaml")["label"]),
        bls=_inclusion(inclusion["bls"], "excludedGroups"),
        fdc=_inclusion(inclusion["fdc"], "excludedCategories"),
        families=_families(yaml_files.read(curation / "families.yaml")),
        fdc_duplicates=_fdc_duplicates(yaml_files.read(curation / "fdc-duplicates.yaml")),
        fdc_vocabulary=_fdc_vocabulary(yaml_files.read(curation / "fdc-vocabulary.yaml")),
        names=_names(sorted((curation / "names").glob("*.yaml"))),
        diet_classes=_diet_classes(yaml_files.read(curation / "diet-classes.yaml")),
        portions=_portions(yaml_files.read(curation / "portions.yaml")),
        properties=_properties(yaml_files.read(curation / "properties.yaml")),
        synonyms=_names(sorted((curation / "synonyms").glob("*.yaml"))),
        descriptions={path.stem: _descriptions(yaml_files.read(path), path.name)
                      for path in sorted((curation / "descriptions").glob("*.yaml"))},
        aisles=_aisles(yaml_files.read(curation / "aisles.yaml")),
        shopping_tiles=frozenset(str(key) for key in yaml_files.read(curation / "shopping-tiles.yaml")),
        food_icons={str(key): str(icon) for key, icon in yaml_files.read(curation / "food-icons.yaml").items()},
        non_food=_non_food(yaml_files.read(curation / "non-food.yaml")),
        seasons={path.stem.removeprefix("seasons-").upper(): _seasons(yaml_files.read(path), path.name)
                 for path in sorted(curation.glob("seasons-*.yaml"))},
        storage=_storage(yaml_files.read(curation / "storage.yaml")),
        soaking=_soaking(yaml_files.read(curation / "soaking.yaml")),
        unbranded=_unbranded(yaml_files.read(curation / "unbranded.yaml")),
        own_foods=_own_foods(yaml_files.read(curation / "foods.yaml")),
    )


def _inclusion(document: dict, excluded_key: str) -> SourceInclusion:
    return SourceInclusion(
        excluded_groups=frozenset(document.get(excluded_key) or ()),
        include=frozenset(str(code) for code in document.get("include") or ()),
        exclude=frozenset(str(code) for code in document.get("exclude") or ()),
        sr_legacy_groups=frozenset(document.get("srLegacyCategories") or ()),
    )


def _families(document: dict) -> Families:
    return Families(
        attach={str(variant): str(base) for variant, base in (document.get("attach") or {}).items()},
        bases=frozenset(str(code) for code in document.get("bases") or ()),
    )


def _fdc_duplicates(document: dict) -> dict[int, str]:
    decisions = {}
    for fdc_id, decision in (document or {}).items():
        if not isinstance(fdc_id, int) or not isinstance(decision, str):
            raise InvalidCuration(f"fdc-duplicates.yaml: '{fdc_id}: {decision}' is not an FDC id with a BLS code or '{FDC_NEW}'")
        decisions[fdc_id] = decision
    return decisions


def _fdc_vocabulary(document: dict) -> FdcVocabulary:
    return FdcVocabulary(
        synonyms={str(word): str(synonym) for word, synonym in (document.get("synonyms") or {}).items()},
        implied={str(word): str(implied) for word, implied in (document.get("implied") or {}).items()},
        ignored_phrases=tuple(str(phrase) for phrase in document.get("ignoredPhrases") or ()),
    )


def _names(paths: list[Path]) -> dict[str, dict[str, list[str]]]:
    names: dict[str, dict[str, list[str]]] = {}
    for path in paths:
        for key, languages in yaml_files.read(path).items():
            if key in names:
                raise InvalidCuration(f"names for {key} are given twice (second time in {path.name})")
            if not isinstance(languages, dict) or not all(isinstance(words, list) and words for words in languages.values()):
                raise InvalidCuration(f"{path.name}: names for {key} must map languages to non-empty lists")
            names[key] = {language: [str(word) for word in words] for language, words in languages.items()}
    return names


def _descriptions(document: dict, file: str) -> dict[str, str]:
    if not all(isinstance(description, str) and description.strip() for description in document.values()):
        raise InvalidCuration(f"descriptions/{file}: every key needs a description")
    return {str(key): description for key, description in document.items()}


def _portions(document: dict) -> dict[str, list[CuratedPortion]]:
    portions = {}
    for key, units in (document or {}).items():
        portions[key] = []
        for unit, spec in units.items():
            fdc_id = spec.get("fdc")
            portion = CuratedPortion(unit=unit, grams=float(spec["grams"]),
                                     origin="SOURCE" if fdc_id is not None else "ESTIMATED", fdc_id=fdc_id)
            if portion.grams <= 0:
                raise InvalidCuration(f"portion {unit} of {key} must weigh more than nothing")
            portions[key].append(portion)
    return portions


def _diet_classes(document: dict) -> DietClasses:
    return DietClasses(
        group_defaults={str(group): _diet_class(value, f"groupDefaults {group}")
                        for group, value in (document.get("groupDefaults") or {}).items()},
        review_patterns={_diet_class(name, f"reviewPatterns key '{name}'"): str(pattern)
                         for name, pattern in (document.get("reviewPatterns") or {}).items()},
        overrides={str(key): _diet_class(value, f"override {key}")
                   for key, value in (document.get("overrides") or {}).items()},
    )


def _diet_class(value: object, where: str) -> str:
    name = str(value).upper()
    if name not in DIET_CLASSES:
        raise InvalidCuration(f"diet-classes.yaml: {where} is '{value}', not one of {', '.join(DIET_CLASSES)}")
    return name


def _aisles(document: dict) -> Aisles:
    def aisles(section: str) -> dict[str, str]:
        return {str(key): _aisle(value, f"{section} {key}") for key, value in (document.get(section) or {}).items()}
    patterns = {_aisle(name, f"sourceNamePatterns key '{name}'"): str(pattern)
                for name, pattern in (document.get("sourceNamePatterns") or {}).items()}
    return Aisles(subgroup_defaults=aisles("subgroupDefaults"), state_defaults=aisles("stateDefaults"),
                  source_name_patterns=patterns, overrides=aisles("overrides"))


def _aisle(value: object, where: str) -> str:
    name = str(value).upper()
    if name not in AISLES:
        raise InvalidCuration(f"aisles: {where} is '{value}', not one of {', '.join(AISLES)}")
    return name


def _non_food(document: dict) -> tuple[NonFood, ...]:
    items = []
    for key, spec in document.items():
        names = {language: [str(word) for word in words] for language, words in spec.items()
                 if language not in ("aisle", "icon")}
        if not names or not all(names.values()):
            raise InvalidCuration(f"non-food.yaml: {key} needs names in every language")
        items.append(NonFood(key=str(key), aisle=_aisle(spec.get("aisle"), f"non-food.yaml: aisle of {key}"),
                             icon=spec.get("icon"), names=names))
    return tuple(items)


def _seasons(document: dict, file: str) -> dict[str, Season]:
    seasons = {}
    for key, spec in (document.get("foods") or {}).items():
        category = _one_of(spec.get("category"), SEASON_CATEGORIES, f"{file}: category of {key}")
        months = {}
        for month, methods in (spec.get("months") or {}).items():
            if not isinstance(month, int) or not 1 <= month <= 12:
                raise InvalidCuration(f"{file}: {key} has month {month}, not 1 to 12")
            months[month] = tuple(_one_of(method, GROWING_METHODS, f"{file}: {key} month {month}") for method in methods)
        seasons[str(key)] = Season(category=category, months=months)
    return seasons


def _storage(document: dict) -> dict[str, Storage]:
    storage = {}
    for key, spec in (document.get("foods") or {}).items():
        place = spec.get("place")
        storage[str(key)] = Storage(
            place=None if place is None else _one_of(place, STORAGE_PLACES, f"storage.yaml: place of {key}"),
            cold_sensitive=bool(spec.get("coldSensitive")),
            ethylene_producer=bool(spec.get("ethyleneProducer")),
            ethylene_sensitive=bool(spec.get("ethyleneSensitive")))
    return storage


def _soaking(document: dict) -> dict[str, float]:
    soaking = {}
    for key, spec in (document.get("foods") or {}).items():
        absorption = float(spec["absorption"])
        if absorption <= 0:
            raise InvalidCuration(f"soaking.yaml: {key} must soak up some water")
        soaking[str(key)] = absorption
    return soaking


def _unbranded(document: dict) -> Unbranded:
    return Unbranded(all_of=frozenset(document["allOf"]), raw_of=frozenset(document["rawOf"]),
                     unless_named=str(document["unlessNamed"]), foods=frozenset(str(key) for key in document["foods"]))


def _own_foods(document: dict) -> dict[str, OwnFood]:
    foods = {}
    for code, spec in document.items():
        values = {str(nutrient): tuple(float(value) for value in (published if isinstance(published, list) else [published]))
                  for nutrient, published in (spec.get("nutrients") or {}).items()}
        mixture = {str(key): float(parts) for key, parts in (spec.get("mixture") or {}).items()}
        if bool(values) == bool(mixture):
            raise InvalidCuration(f"foods.yaml: {code} needs either nutrients or a mixture")
        if not all(values.values()) or any(value < 0 for published in values.values() for value in published):
            raise InvalidCuration(f"foods.yaml: {code} needs values of zero or more for each nutrient it lists")
        if any(parts <= 0 for parts in mixture.values()):
            raise InvalidCuration(f"foods.yaml: every part of {code} must weigh something")
        foods[str(code)] = OwnFood(states=tuple(spec.get("states") or ()), values=values, mixture=mixture)
    return foods


def _one_of(value: object, allowed: tuple[str, ...], where: str) -> str:
    name = str(value).upper()
    if name not in allowed:
        raise InvalidCuration(f"{where} is '{value}', not one of {', '.join(allowed)}")
    return name


def _properties(document: dict) -> dict[str, Properties]:
    return {key: Properties(density_g_per_ml=spec.get("density"), negligible=spec.get("negligible"))
            for key, spec in (document or {}).items()}
