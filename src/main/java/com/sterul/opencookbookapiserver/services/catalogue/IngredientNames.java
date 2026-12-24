package com.sterul.opencookbookapiserver.services.catalogue;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Normalises names and phrases for lookup, and splits them into parts. */
public final class IngredientNames {

    /** Websites put non-breaking and thin spaces between an amount and its unit. */
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Zs}]+");
    /** Not the comma of a number: "1,5 kg", "1,500 g". */
    private static final Pattern COMMA = Pattern.compile("\\s*+(?:(?<!\\d),|,(?!\\d))\\s*+");

    private IngredientNames() {
    }

    /** Trimmed, single-spaced and composed: some websites write "à" as "a" and a combining accent. */
    public static String tidy(String name) {
        return WHITESPACE.matcher(Normalizer.normalize(name, Normalizer.Form.NFC)).replaceAll(" ").trim();
    }

    /** Tidy and lower case. */
    public static String normalise(String name) {
        return tidy(name).toLowerCase(Locale.ROOT);
    }

    /** As {@link #splitOutsideBrackets} at commas. */
    public static List<String> commaParts(String text) {
        return splitOutsideBrackets(text, COMMA);
    }

    /** "400 g" of "(400 g)"; any other text as it is. */
    public static String withoutEnclosingBrackets(String text) {
        return text.startsWith("(") && text.endsWith(")") ? text.substring(1, text.length() - 1) : text;
    }

    /** "Joghurt, Beeren (Himbeeren, Brombeeren)" is two parts. */
    public static List<String> splitOutsideBrackets(String text, Pattern separator) {
        var parts = new ArrayList<String>();
        var depth = 0;
        var start = 0;
        for (var i = 0; i < text.length(); i++) {
            var character = text.charAt(i);
            if (character == '(' || character == '[') {
                depth++;
            } else if ((character == ')' || character == ']') && depth > 0) {
                depth--;
            } else if (depth == 0) {
                var match = separator.matcher(text).region(i, text.length()).useTransparentBounds(true);
                if (match.lookingAt()) {
                    parts.add(text.substring(start, i).trim());
                    start = match.end();
                    i = start - 1;
                }
            }
        }
        parts.add(text.substring(start).trim());
        return parts.stream().filter(part -> !part.isEmpty()).toList();
    }
}
