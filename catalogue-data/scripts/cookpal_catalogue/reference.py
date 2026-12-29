"""Units, states and the per-language lexicons: fixed reference data shipped next to the catalogue."""

from dataclasses import dataclass, field
from pathlib import Path

from cookpal_catalogue import yaml_files

UNIT_KINDS = ("MASS", "VOLUME", "COUNT", "PINCH", "VAGUE")
STATE_KINDS = ("PREPARATION", "PROCESSING")


@dataclass(frozen=True)
class Unit:
    key: str
    kind: str
    grams: float | None = None
    millilitres: float | None = None
    size_of: str | None = None
    factor: float | None = None
    # COUNT units of containers: what one usually holds, for foods without a portion of their own.
    typical_grams: float | None = None
    typical_millilitres: float | None = None
    # What a food is sold in: a size stated beside it is one package's.
    packaging: bool = False


@dataclass(frozen=True)
class State:
    key: str
    kind: str
    unprepared: bool = False


@dataclass(frozen=True)
class Lexicon:
    language: str
    units: dict[str, tuple[str, ...]]
    states: dict[str, tuple[str, ...]]
    # Phrases that describe a preparation without being one ("ohne Fett", "Pfanne").
    preparation_context: tuple[str, ...] = ()
    # Phrases saying an ingredient is only used a little, for greasing, dusting or garnish ("für die Form").
    sparing_uses: tuple[str, ...] = ()
    # Words saying how a food is cut, served or used ("gehackt", "lauwarm"), not what it is.
    descriptions: tuple[str, ...] = ()
    # Endings an adjective takes, so that a state word is found inflected ("gekochte"); build only, not shipped.
    inflections: tuple[str, ...] = ("",)
    # Words between a line's amount or unit and its name, not part of the name ("de" in "200 g de farine").
    connectors: tuple[str, ...] = ()
    # Number words a line may start with ("une gousse d'ail").
    numbers: dict[str, float] = field(default_factory=dict)
    # Words joining the ends of an amount range ("2 à 3").
    range_words: tuple[str, ...] = ()
    # Words starting an alternative with its own amount ("or 1 cup cheddar"): the line's first food counts.
    alternative_words: tuple[str, ...] = ()
    # Words adding to a line's amount ("1/2 cup plus 2 tbsp") or starting a note ("plus extra to serve").
    addition_words: tuple[str, ...] = ()
    # Words saying a stated size is per piece ("je 150 g"), as a container's is; else it is the whole line's.
    per_piece_words: tuple[str, ...] = ()
    # Unit keys offered first where a unit is chosen, in this order.
    common_units: tuple[str, ...] = ()


@dataclass(frozen=True)
class Reference:
    units: dict[str, Unit]
    states: dict[str, State]
    bls_preparation_digits: dict[str, str]
    lexicons: dict[str, Lexicon]
    # Names of the Fluent Emoji a shopping list tile may show.
    icons: frozenset[str] = frozenset()

    def state_words(self, language: str) -> dict[str, str]:
        """Lower-case state word -> state key, for one language."""
        return {word.lower(): state for state, words in self.lexicons[language].states.items() for word in words}


class InvalidReference(ValueError):
    pass


def _icon_names(path: Path) -> frozenset[str]:
    """One icon name per line; lines starting with # are comments."""
    return frozenset(line.strip() for line in path.read_text(encoding="utf-8").splitlines()
                     if line.strip() and not line.startswith("#"))


def load(curation: Path) -> Reference:
    units = _units(yaml_files.read(curation / "units.yaml")["units"])
    states_document = yaml_files.read(curation / "states.yaml")
    states = _states(states_document["states"])
    digits = {str(digit): state for digit, state in states_document["blsPreparationDigits"].items()}
    _require_known(digits.values(), states, "BLS preparation digit")
    lexicons = {}
    for path in sorted((curation / "lexicon").glob("*.yaml")):
        lexicon = _lexicon(yaml_files.read(path))
        _require_known(lexicon.units, units, f"unit in {path.name}")
        _require_known(lexicon.common_units, lexicon.units, f"common unit in {path.name}")
        _require_known(lexicon.states, states, f"state in {path.name}")
        _require_plain_descriptions(lexicon, path.name)
        lexicons[lexicon.language] = lexicon
    fluent, own = _icon_names(curation / "fluent-icons.txt"), _icon_names(curation / "own-icons.txt")
    if fluent & own:
        raise InvalidReference(f"own-icons.txt: {sorted(fluent & own)} are Fluent Emoji names already")
    icons = fluent | own
    reference = Reference(units=units, states=states, bls_preparation_digits=digits, lexicons=lexicons, icons=icons)
    _require_unambiguous_words(reference)
    return reference


def _units(document: dict) -> dict[str, Unit]:
    units = {key: Unit(key=key, kind=spec["kind"], grams=spec.get("grams"), millilitres=spec.get("millilitres"),
                       size_of=spec.get("sizeOf"), factor=spec.get("factor"),
                       typical_grams=spec.get("typicalGrams"), typical_millilitres=spec.get("typicalMillilitres"),
                       packaging=bool(spec.get("packaging", False)))
             for key, spec in document.items()}
    for unit in units.values():
        if unit.kind not in UNIT_KINDS:
            raise InvalidReference(f"unit {unit.key} has unknown kind {unit.kind}")
        required = {"MASS": unit.grams, "VOLUME": unit.millilitres, "PINCH": unit.grams}
        if unit.kind in required and not required[unit.kind]:
            raise InvalidReference(f"{unit.kind} unit {unit.key} needs its amount")
        typical = [size for size in (unit.typical_grams, unit.typical_millilitres) if size is not None]
        if typical and (unit.kind != "COUNT" or unit.size_of is not None or len(typical) > 1 or typical[0] <= 0):
            raise InvalidReference(f"unit {unit.key}: a typical size belongs to a plain COUNT unit, in grams or millilitres")
        if unit.packaging and (unit.kind != "COUNT" or unit.size_of is not None):
            raise InvalidReference(f"unit {unit.key}: packaging is a plain COUNT unit; its sizes are packaging too")
        if unit.size_of is not None:
            base = units.get(unit.size_of)
            if unit.kind != "COUNT" or base is None or base.kind != "COUNT" or base.size_of or not unit.factor:
                raise InvalidReference(f"unit {unit.key} must be a COUNT scaling a plain COUNT unit by a factor")
    return units


def _states(document: dict) -> dict[str, State]:
    states = {key: State(key=key, kind=spec["kind"], unprepared=bool(spec.get("unprepared", False)))
              for key, spec in document.items()}
    for state in states.values():
        if state.kind not in STATE_KINDS:
            raise InvalidReference(f"state {state.key} has unknown kind {state.kind}")
    return states


def _lexicon(document: dict) -> Lexicon:
    return Lexicon(
        language=document["language"],
        units={key: tuple(str(word) for word in words) for key, words in document["units"].items()},
        states={key: tuple(str(word) for word in words) for key, words in document["states"].items()},
        preparation_context=tuple(str(phrase) for phrase in document.get("preparationContext") or ()),
        sparing_uses=tuple(str(phrase) for phrase in document.get("sparingUses") or ()),
        descriptions=tuple(str(word) for word in document.get("descriptions") or ()),
        inflections=tuple(str(ending) for ending in document.get("inflections") or ("",)),
        connectors=tuple(str(word) for word in document.get("connectors") or ()),
        numbers=_numbers(document.get("numbers") or {}, document["language"]),
        range_words=tuple(str(word) for word in document.get("rangeWords") or ()),
        alternative_words=tuple(str(word) for word in document.get("alternativeWords") or ()),
        addition_words=tuple(str(word) for word in document.get("additionWords") or ()),
        per_piece_words=tuple(str(word) for word in document.get("perPieceWords") or ()),
        common_units=tuple(document.get("commonUnits") or ()),
    )


def _numbers(document: dict, language: str) -> dict[str, float]:
    if not all(isinstance(value, (int, float)) and value > 0 for value in document.values()):
        raise InvalidReference(f"number words in {language}.yaml need a positive value")
    return {str(word): float(value) for word, value in document.items()}


def _require_known(keys, known: dict, what: str) -> None:
    unknown = sorted(set(keys) - known.keys())
    if unknown:
        raise InvalidReference(f"unknown {what}: {unknown}")


def _require_plain_descriptions(lexicon: Lexicon, file: str) -> None:
    """A description is neither a unit nor a state: those change the amount or the food, a description does not."""
    vocabulary = {word.lower() for words in (*lexicon.units.values(), *lexicon.states.values()) for word in words}
    clashes = sorted(word for word in lexicon.descriptions if word.lower() in vocabulary)
    if clashes:
        raise InvalidReference(f"descriptions in {file} that are also unit or state words: {clashes}")


def _require_unambiguous_words(reference: Reference) -> None:
    """A word may appear in several languages, but must mean the same thing in all of them."""
    for vocabulary in ("units", "states"):
        meanings: dict[str, str] = {}
        for lexicon in reference.lexicons.values():
            for key, words in getattr(lexicon, vocabulary).items():
                for word in words:
                    known = meanings.setdefault(word.lower(), key)
                    if known != key:
                        raise InvalidReference(f"{vocabulary[:-1]} word '{word}' means both {known} and {key}")
