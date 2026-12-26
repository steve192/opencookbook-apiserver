"""Foods of our own: what recipes use and neither BLS nor FDC has; see curation/foods.yaml.

Their nutrients are the median of published values, or computed from the catalogue foods they are mixed from.
"""

from cookpal_catalogue import nutrients as nutrient_values
from cookpal_catalogue.catalogue.model import LANGUAGES, Food, Report, own_key
from cookpal_catalogue.curation import Curation, InvalidCuration, OwnFood
from cookpal_catalogue.nutrients import ImplausibleNutrients, IncompleteNutrients, Nutrients
from cookpal_catalogue.reference import Reference


def build(reference: Reference, curation: Curation, source_foods: dict[str, Food], report: Report) -> dict[str, Food]:
    """Own foods by key. One mixed from a food the sources no longer have is reported and left out."""
    foods = {}
    for code, own in curation.own_foods.items():
        key = own_key(code)
        names = curation.names.get(key, {})
        if missing := [language for language in LANGUAGES if not names.get(language)]:
            raise InvalidCuration(f"foods.yaml: {code} needs names in {', '.join(missing)}, under {key} in names/")
        if unknown := set(own.states) - reference.states.keys():
            raise InvalidCuration(f"foods.yaml: {code} has unknown states {', '.join(sorted(unknown))}")
        if gone := own.mixture.keys() - source_foods.keys():
            report.stale("foods.yaml", (f"{code}: mixed from {ingredient}" for ingredient in gone))
            continue
        display_names = {language: names[language][0] for language in LANGUAGES}
        foods[key] = Food(key=key, source_type="COOKPAL", source_code=code, source_name=display_names["en"],
                          source_names=display_names, states=tuple(sorted(own.states)),
                          nutrients=_nutrients(code, own, source_foods))
    report.add("summary", f"own foods: {len(foods)}")
    return foods


def _nutrients(code: str, own: OwnFood, source_foods: dict[str, Food]) -> Nutrients:
    if own.mixture:
        return nutrient_values.of_mixture([(source_foods[key].nutrients, parts) for key, parts in own.mixture.items()])
    try:
        return nutrient_values.from_published(own.values, code)
    except (ImplausibleNutrients, IncompleteNutrients) as invalid:
        raise InvalidCuration(f"foods.yaml: {invalid}") from invalid
