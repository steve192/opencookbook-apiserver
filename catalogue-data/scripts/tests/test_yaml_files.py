import pytest

from cookpal_catalogue import curation, reference
from cookpal_catalogue.yaml_files import RepeatedKey


@pytest.mark.parametrize("file, content, load", [
    ("foods.yaml", "mirin: {mixture: {bls-N110000: 1}}\nmirin: {mixture: {bls-N110000: 1}}\n", curation.load),
    ("units.yaml", "units:\n  gram: {kind: MASS, grams: 1}\n  gram: {kind: MASS, grams: 2}\n", reference.load),
])
def test_a_key_listed_twice_is_refused_in_every_file(curation_dir, file, content, load):
    (curation_dir / file).write_text(content, encoding="utf-8")

    with pytest.raises(RepeatedKey, match=f"{file}: (mirin|gram) is listed more than once"):
        load(curation_dir)
