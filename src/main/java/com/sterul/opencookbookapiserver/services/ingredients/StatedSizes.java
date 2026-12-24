package com.sterul.opencookbookapiserver.services.ingredients;

import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;
import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;

/**
 * The weight or volume a line states beside its count: "2 Süßkartoffeln (ca. 1 kg)", "1 can (14 oz) coconut milk",
 * "1 (8-oz.) jar olives", "2 salmon fillets (5 oz each)". One word may stand before or after the size ("à 150 g",
 * "150 g chacun").
 */
@Component
public class StatedSizes {

    private static final Pattern SIZE = Pattern.compile(
            "^(?:(?<before>\\p{L}++)\\.?\\s*+)?(?<amount>" + Amounts.REGEX + ")(?:-|\\s*+)(?<unit>\\p{L}.*)$");

    private final UnitLexicon unitLexicon;
    private final LineWords lineWords;

    public StatedSizes(UnitLexicon unitLexicon, LineWords lineWords) {
        this.unitLexicon = unitLexicon;
        this.lineWords = lineWords;
    }

    /**
     * @param unit     a mass or volume unit
     * @param perPiece whether a word says the size is per piece ("je 150 g")
     */
    public record StatedSize(float amount, CatalogueDataset.Unit unit, boolean perPiece) {
    }

    /** The first part of a note that is a size; empty where none is. */
    public Optional<StatedSize> in(String note) {
        if (note == null || note.isBlank()) {
            return Optional.empty();
        }
        return IngredientNames.commaParts(note).stream()
                .map(this::of)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** Whether one part of a note, or a bracket's content, is a size and nothing else. */
    public boolean isSize(String part) {
        return of(part).isPresent();
    }

    private Optional<StatedSize> of(String part) {
        var text = IngredientNames.withoutEnclosingBrackets(IngredientNames.tidy(part));
        var match = SIZE.matcher(text);
        if (!match.matches()) {
            return Optional.empty();
        }
        var amount = match.group("amount");
        var before = match.group("before");
        var words = text.substring(match.start("unit"));
        var whole = measure(words);
        if (whole.isPresent()) {
            return Optional.of(size(amount, whole.get(), isPerPieceWord(before)));
        }
        var lastSpace = words.lastIndexOf(' ');
        if (lastSpace < 0) {
            return Optional.empty();
        }
        var after = words.substring(lastSpace + 1);
        return measure(words.substring(0, lastSpace))
                .map(unit -> size(amount, unit, isPerPieceWord(before) || isPerPieceWord(after)));
    }

    private static StatedSize size(String amount, CatalogueDataset.Unit unit, boolean perPiece) {
        return new StatedSize(Amounts.parse(amount, unit.countsInThousands()), unit, perPiece);
    }

    private boolean isPerPieceWord(String word) {
        return word != null && lineWords.isPerPiece(word);
    }

    private Optional<CatalogueDataset.Unit> measure(String word) {
        return unitLexicon.resolve(word).filter(unit ->
                unit.kind() == CatalogueDataset.UnitKind.MASS || unit.kind() == CatalogueDataset.UnitKind.VOLUME);
    }
}
