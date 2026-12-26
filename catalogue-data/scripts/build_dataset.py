"""sources/ + curation/ -> src/main/resources/catalogue/ (after a curation change; new releases: import_sources.py).

The report goes to local/build-report.txt.
"""

import sys

from cookpal_catalogue import catalogue, curation, dataset, extraction, feature_facts, non_food, paths, reference
from cookpal_catalogue.curation import InvalidCuration
from cookpal_catalogue.tables import read_table
from cookpal_catalogue.yaml_files import RepeatedKey


def main() -> int:
    try:
        references = reference.load(paths.CURATION)
        curated = curation.load(paths.CURATION)
        sources = catalogue.Sources(
            bls_foods=read_table(paths.BLS_FOODS),
            fdc_foods=read_table(paths.FDC_FOODS),
            fdc_portions=read_table(paths.FDC_PORTIONS),
        )
        foods, report = catalogue.build(references, curated, sources)
        non_food_items = non_food.check(references, curated, foods)
        facts = feature_facts.build(curated, foods, report)
    except (InvalidCuration, reference.InvalidReference, RepeatedKey) as invalid:
        # A build that stopped to ask something still owes the report that says what to decide.
        if isinstance(invalid, catalogue.UndecidedFoods):
            _write_report(invalid.report)
            print(f"Report: {paths.BUILD_REPORT.relative_to(paths.CATALOGUE_DATA)}", file=sys.stderr)
        print(f"Dataset not built: {invalid}", file=sys.stderr)
        return 1

    checksum = dataset.write(paths.DATASET, curated.label, foods, non_food_items, facts, references,
                             extraction.read_provenance())
    _write_report(report)
    bases = sum(1 for food in foods if food.variant_of is None)
    print(f"{len(foods)} foods ({bases} bases) -> {paths.DATASET.relative_to(paths.REPOSITORY)}, checksum {checksum[:12]}")
    for topic, lines in sorted(report.lines.items()):
        print(f"  {topic}: {len(lines)}")
    print(f"Report: {paths.BUILD_REPORT.relative_to(paths.CATALOGUE_DATA)}")
    return 0


def _write_report(report: catalogue.Report) -> None:
    paths.BUILD_REPORT.parent.mkdir(parents=True, exist_ok=True)
    with paths.BUILD_REPORT.open("w", encoding="utf-8") as file:
        for topic, lines in sorted(report.lines.items()):
            file.write(f"## {topic} ({len(lines)})\n")
            file.writelines(f"{line}\n" for line in lines)
            file.write("\n")


if __name__ == "__main__":
    sys.exit(main())
