"""Writes the shipped dataset as deterministic JSON plus a manifest; the apiserver re-imports on a new checksum."""

import hashlib
import json
from dataclasses import asdict
from pathlib import Path

from cookpal_catalogue.catalogue import LANGUAGES, Food
from cookpal_catalogue.curation import NonFood
from cookpal_catalogue.extraction import Provenance
from cookpal_catalogue.feature_facts import FeatureFacts, SeasonalProduce
from cookpal_catalogue.reference import Lexicon, Reference

CONTENT_FILES = ("catalogue.json", "units.json", "states.json", "lexicons.json", "non-food.json", "seasonal.json",
                 "soaking.json", "shopping-tiles.json")

# Citations as the publisher words them, per release; a new release fails the build until it is added here.
CITATIONS = {
    "BLS": {
        "4.0 (2025)": "Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0 - Deutsche "
                      "Nährstoffdatenbank. Karlsruhe. DOI: 10.25826/Data20251217-134202-0",
    },
}

# Attribution per source; {releases} and {citation} are filled from the downloads the extracts were made from.
ATTRIBUTIONS = {
    "BLS": {
        "name": "Bundeslebensmittelschlüssel (BLS)",
        "homepage": "https://www.blsdb.de",
        "text": "Nährwertdaten: {citation}. Auszug; Werte vereinheitlicht, Bezeichnungen, Portionsgewichte und "
                "Dichten ergänzt.",
        "license": "CC BY 4.0",
        "licenseUrl": "https://creativecommons.org/licenses/by/4.0/",
    },
    "FDC": {
        "name": "USDA FoodData Central",
        "homepage": "https://fdc.nal.usda.gov",
        "text": "Additional data: U.S. Department of Agriculture, Agricultural Research Service. FoodData Central "
                "({releases}), fdc.nal.usda.gov.",
        "license": "CC0 1.0",
        "licenseUrl": "https://creativecommons.org/publicdomain/zero/1.0/",
    },
    "COOKPAL": {
        "name": "CookPal",
        "homepage": "https://cookpal.io",
        "text": "Foods neither BLS nor FoodData Central has: medians of published values and mixtures of catalogue "
                "foods, compiled by CookPal. Contains public sector information (McCance and Widdowson's Composition "
                "of Foods Integrated Dataset) licensed under the Open Government Licence v3.0.",
        "license": "OGL v3.0",
        "licenseUrl": "https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/",
    },
}


def write(target: Path, label: str, foods: list[Food], non_food: list[NonFood], facts: FeatureFacts,
          reference: Reference, provenance: list[Provenance]) -> str:
    """Writes every file and returns the checksum."""
    target.mkdir(parents=True, exist_ok=True)
    contents = {
        "catalogue.json": {"foods": [_food(food) for food in foods]},
        "units.json": {"units": [_without_empty(asdict(unit)) for unit in reference.units.values()]},
        "states.json": {"states": [_without_empty(asdict(state)) for state in reference.states.values()]},
        "lexicons.json": {"lexicons": [_shipped_lexicon(reference.lexicons[language]) for language in LANGUAGES]},
        "non-food.json": {"items": [_non_food(item) for item in non_food]},
        "seasonal.json": {"produce": [_seasonal(produce) for produce in facts.seasonal]},
        "soaking.json": {"foods": [{"food": key, "absorption": absorption} for key, absorption in facts.soaking.items()]},
        "shopping-tiles.json": {"tiles": [{"food": key, "names": names} for key, names in facts.shopping_tiles.items()]},
    }
    digest = hashlib.sha256()
    for name in CONTENT_FILES:
        encoded = _encode(contents[name])
        (target / name).write_bytes(encoded)
        digest.update(encoded)
    checksum = digest.hexdigest()
    manifest = {
        "label": label,
        "checksum": checksum,
        "files": list(CONTENT_FILES),
        "languages": list(LANGUAGES),
        "foods": len(foods),
        "attributions": attributions(provenance),
        "sources": [asdict(entry) for entry in provenance],
    }
    (target / "manifest.json").write_bytes(_encode(manifest))
    return checksum


def attributions(provenance: list[Provenance]) -> list[dict]:
    result = []
    for source, attribution in ATTRIBUTIONS.items():
        releases = [entry.release for entry in provenance if entry.source == source]
        text = attribution["text"].format(releases=", ".join(releases), citation=_citation(source, releases))
        result.append({"source": source, **attribution, "text": text})
    return result


def _citation(source: str, releases: list[str]) -> str:
    citations = CITATIONS.get(source, {})
    missing = [release for release in releases if source in CITATIONS and release not in citations]
    if missing:
        raise ValueError(f"No citation for {source} {', '.join(missing)}: add it to CITATIONS in dataset.py")
    return "; ".join(citations[release] for release in releases if release in citations)


def _food(food: Food) -> dict:
    return _without_empty({
        "key": food.key,
        "variantOf": food.variant_of,
        "source": {"type": food.source_type, "code": food.source_code, "name": food.source_name},
        "states": list(food.states),
        "dietClass": food.diet_class,
        "aisle": food.aisle,
        "icon": food.icon,
        "negligible": food.negligible,
        "densityGPerMl": food.density_g_per_ml,
        "nutrients": _camel(food.nutrients.as_dict()),
        "names": [{"language": name.language, "name": name.text, "display": name.display} for name in food.names],
        "portions": [{"unit": portion.unit, "grams": portion.grams, "origin": portion.origin} for portion in food.portions],
    })


def _seasonal(produce: SeasonalProduce) -> dict:
    return _without_empty({
        "food": produce.key,
        "category": produce.category,
        "seasons": {region: {str(month): list(methods) for month, methods in sorted(months.items())}
                    for region, months in produce.seasons.items()},
        "storage": None if produce.storage is None else _without_empty(asdict(produce.storage)),
    })


def _non_food(item: NonFood) -> dict:
    return _without_empty({
        "key": item.key,
        "aisle": item.aisle,
        "icon": item.icon,
        "names": [{"language": language, "name": word, "display": index == 0}
                  for language, words in item.names.items() for index, word in enumerate(words)],
    })


def _camel(values: dict) -> dict:
    return {_camel_case(key): value for key, value in values.items()}


def _camel_case(snake: str) -> str:
    head, *tail = snake.split("_")
    return head + "".join(part.capitalize() for part in tail)


def _without_empty(values: dict) -> dict:
    """Drops absent, False and empty optional fields, which keeps the shipped files small and diffs readable."""
    return {_camel_case(key): value for key, value in values.items() if _present(value)}


def _present(value) -> bool:
    if isinstance(value, (list, tuple, dict)):
        return len(value) > 0
    return value is not None and value is not False


def _encode(document: dict) -> bytes:
    return (json.dumps(document, ensure_ascii=False, sort_keys=True, indent=1) + "\n").encode("utf-8")


def _shipped_lexicon(lexicon: Lexicon) -> dict:
    build_only = {"inflections", "preparation_context"}
    return _without_empty({key: value for key, value in asdict(lexicon).items() if key not in build_only})
