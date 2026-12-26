import pytest

from cookpal_catalogue import nutrients
from cookpal_catalogue.curation import Aisles, DietClasses, InvalidCuration, OwnFood
from cookpal_catalogue.nutrients import Nutrients
from tests.test_catalogue import bls_row, build
from tests.test_feature_facts import load_with

NAMES = {"de": ["Mirin"], "en": ["Mirin"], "fr": ["Mirin"]}
SOURDOUGH = OwnFood(states=(), values={}, mixture={"bls-C214200": 1, "bls-N110000": 1})
FLOUR = bls_row("C214200", "Weizen Mehl", "Wheat flour", 340)
WATER = bls_row("N110000", "Trinkwasser", "Water", 0)


def published(**values):
    return OwnFood(states=(), values={nutrient: value if isinstance(value, tuple) else (value,)
                                      for nutrient, value in values.items()}, mixture={})


def build_own(own, bls_rows=(), names=None):
    return build(bls_rows, own_foods={"mirin": own}, names={"cookpal-mirin": NAMES if names is None else names},
                 diet_classes=DietClasses(group_defaults={"C": "VEGAN", "N": "VEGAN"}, review_patterns={},
                                          overrides={"cookpal-mirin": "VEGAN"}),
                 aisles=Aisles(subgroup_defaults={"C2": "BAKING", "N1": "OTHER"}, state_defaults={},
                               source_name_patterns={}, overrides={"cookpal-mirin": "OILS_SPICES_SAUCES"}))


class TestPublishedFoods:

    def test_an_own_food_is_a_food_like_any_other(self):
        foods, _ = build_own(published(protein=0, fat=0, carbohydrates=50))

        mirin = foods["cookpal-mirin"]
        assert (mirin.source_type, mirin.source_code, mirin.source_name) == ("COOKPAL", "mirin", "Mirin")
        assert mirin.nutrients.energy_kcal == 200

    def test_several_publications_give_their_median(self):
        foods, _ = build_own(published(protein=(1, 9, 2), fat=0, carbohydrates=(10, 20)))

        assert foods["cookpal-mirin"].nutrients.protein == 2
        assert foods["cookpal-mirin"].nutrients.carbohydrates == 15

    def test_water_nobody_states_is_what_the_rest_leaves(self):
        foods, _ = build_own(published(protein=5, fat=5, carbohydrates=40, fibre=8, salt=2))

        assert foods["cookpal-mirin"].nutrients.water == 40

    def test_erythritol_has_no_energy(self):
        assert nutrients.from_published({"protein": (0,), "fat": (0,), "carbohydrates": (100,), "erythritol": (100,)},
                                        "erythritol").energy_kcal == 0

    @pytest.mark.parametrize("values, complaint", [
        (dict(protein=50, fat=30, carbohydrates=40), "add up to 120.0 g"),
        (dict(protein=5, fat=3), "carbohydrates"),
        (dict(protein=5, fat=3, carbohydrates=4, caffeine=1), "states caffeine"),
    ])
    def test_values_that_describe_no_food_stop_the_build(self, values, complaint):
        with pytest.raises(InvalidCuration, match=complaint):
            build_own(published(**values))

    def test_a_food_without_a_name_in_every_language_stops_the_build(self):
        with pytest.raises(InvalidCuration, match="mirin needs names in fr"):
            build_own(published(protein=0, fat=0, carbohydrates=50), names={"de": ["Mirin"], "en": ["Mirin"]})


class TestMixtures:

    def test_a_mixture_weighs_its_parts(self):
        foods, _ = build_own(SOURDOUGH, [FLOUR, WATER])

        assert foods["cookpal-mirin"].nutrients.energy_kcal == 170

    def test_a_value_one_part_lacks_is_unknown_for_the_mixture(self):
        def part(fibre):
            return Nutrients(energy_kcal=0, energy_kj=0, protein=0, carbohydrates=0, fat=0, saturated_fat=0, sugar=0,
                             fibre=fibre, salt=0, water=0)

        assert nutrients.of_mixture([(part(4), 1), (part(None), 1)]).fibre is None

    def test_a_mixture_of_a_food_a_release_dropped_is_reported_and_left_out(self):
        foods, report = build_own(SOURDOUGH, [FLOUR])

        assert "cookpal-mirin" not in foods
        assert report.lines["stale curation in foods.yaml (ignored)"] == ["mirin: mixed from bls-N110000"]


class TestCuration:

    @pytest.mark.parametrize("content, complaint", [
        ("mirin: {}\n", "either nutrients or a mixture"),
        ("mirin:\n  nutrients: {protein: 1}\n  mixture: {bls-N110000: 1}\n", "either nutrients or a mixture"),
        ("mirin:\n  nutrients: {protein: -1}\n", "zero or more"),
        ("mirin:\n  mixture: {bls-N110000: 0}\n", "must weigh something"),
    ])
    def test_an_entry_that_makes_no_food_is_refused(self, curation_dir, content, complaint):
        with pytest.raises(InvalidCuration, match=complaint):
            load_with(curation_dir, "foods.yaml", content)
