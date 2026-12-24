package com.sterul.opencookbookapiserver.services.ingredients;

import java.text.Normalizer;
import java.util.regex.Pattern;

/** Amounts as recipes write them: "2", "1,5", "1/2", "½", "1½", "1 1/2" or "1-1/2". */
public final class Amounts {

    /** Matches one amount; possessive, so it never backtracks. */
    public static final String REGEX = "(?:\\d++(?:[.,]\\d++)?(?:/\\d++|(?:\\s++|-)\\d++/\\d++|\\s*+\\p{No})?|\\p{No})";

    /** Between the whole number and the fraction of "1 1/2" or "1-1/2". */
    private static final Pattern MIXED_JOINT = Pattern.compile("\\s++|-");
    private static final Pattern VULGAR_FRACTION = Pattern.compile("\\p{No}");
    private static final Pattern NUMBER_WITH_VULGAR_FRACTION = Pattern.compile("(\\d++(?:\\.\\d++)?)(\\p{No})");
    private static final String FRACTION_SLASH = "⁄";
    /** "1.000", "1,500": a separator before every three digits. */
    private static final Pattern THOUSANDS = Pattern.compile("[1-9]\\d{0,2}(?:[.,]\\d{3})++");

    private Amounts() {
    }

    /**
     * @param written     the amount alone
     * @param inThousands whether the unit after it counts in thousands, which makes "1.000" a thousand rather than one
     * @throws NumberFormatException if it is no amount
     */
    public static float parse(String written, boolean inThousands) {
        var amount = written.trim();
        return inThousands && THOUSANDS.matcher(amount).matches()
                ? Float.parseFloat(amount.replace(".", "").replace(",", ""))
                : parse(amount);
    }

    private static float parse(String written) {
        var amount = written.replace(',', '.');
        var parts = MIXED_JOINT.split(amount);
        if (parts.length > 1) {
            return Float.parseFloat(parts[0]) + fraction(parts[1]);
        }
        var mixed = NUMBER_WITH_VULGAR_FRACTION.matcher(amount);
        if (mixed.matches()) {
            return Float.parseFloat(mixed.group(1)) + vulgarFraction(mixed.group(2));
        }
        return fraction(amount);
    }

    /** "1/2", "½" or a plain number. */
    private static float fraction(String part) {
        if (VULGAR_FRACTION.matcher(part).matches()) {
            return vulgarFraction(part);
        }
        if (part.contains("/")) {
            var terms = part.split("/");
            return Float.parseFloat(terms[0]) / Float.parseFloat(terms[1]);
        }
        return Float.parseFloat(part);
    }

    /** "½" decomposes to "1⁄2"; other number signs ("²") count as nothing. */
    private static float vulgarFraction(String fraction) {
        var terms = Normalizer.normalize(fraction, Normalizer.Form.NFKD).split(FRACTION_SLASH);
        if (terms.length != 2) {
            return 0F;
        }
        return (float) Integer.parseInt(terms[0]) / Integer.parseInt(terms[1]);
    }
}
