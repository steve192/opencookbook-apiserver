import shutil

import pytest

from cookpal_catalogue import paths


@pytest.fixture
def curation_dir(tmp_path):
    target = tmp_path / "curation"
    shutil.copytree(paths.CURATION, target)
    return target
