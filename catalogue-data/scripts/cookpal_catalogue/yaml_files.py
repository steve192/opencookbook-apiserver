"""Reads the YAML files people write under curation/."""

from pathlib import Path
from typing import Any

import yaml


class RepeatedKey(ValueError):
    pass


class _UniqueKeyLoader(yaml.SafeLoader):
    """YAML keeps only the last of two equal keys, which would silently drop the first one's entry."""

    def construct_mapping(self, node, deep=False):
        keys = [self.construct_object(key, deep=deep) for key, _ in node.value]
        if repeated := {str(key) for key in keys if keys.count(key) > 1}:
            raise RepeatedKey(f"{Path(self.name).name}: {', '.join(sorted(repeated))} is listed more than once")
        return super().construct_mapping(node, deep)


def read(path: Path) -> Any:
    with path.open(encoding="utf-8") as file:
        return yaml.load(file, _UniqueKeyLoader) or {}
