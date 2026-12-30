package com.sterul.opencookbookapiserver.services.diary;

import java.util.regex.Pattern;

import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;

/** The number under a barcode, as shops use it for one product worldwide. */
public final class Barcode {

    /** EAN-8, UPC-A, EAN-13. */
    private static final Pattern DIGITS = Pattern.compile("\\d{8}|\\d{12}|\\d{13}");
    /** As {@link #gtin} gives it back. */
    public static final String STORED = "\\d{8}|\\d{13}";
    private static final int UPC_LENGTH = 12;
    private static final int EAN_13_LENGTH = 13;
    /** Printed by the shop itself: holds the weight or price of what is in the bag, so it names no product. */
    private static final String SHOP_PREFIX = "2";
    private static final int MODULO = 10;

    private Barcode() {
    }

    /** As stored: an UPC-A is an EAN-13 without its leading zero. */
    public static String gtin(String typed) {
        if (!DIGITS.matcher(typed).matches() || !hasValidCheckDigit(typed)) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Not a barcode number");
        }
        var gtin = typed.length() == UPC_LENGTH ? "0" + typed : typed;
        if (gtin.length() == EAN_13_LENGTH && gtin.startsWith(SHOP_PREFIX)) {
            throw new ApiException(ApiErrorCode.SHOP_BARCODE);
        }
        return gtin;
    }

    /** Weights 3 and 1 in turn, from the right; with the check digit the sum is a multiple of ten. */
    private static boolean hasValidCheckDigit(String digits) {
        var sum = 0;
        for (var fromRight = 0; fromRight < digits.length(); fromRight++) {
            var digit = Character.digit(digits.charAt(digits.length() - 1 - fromRight), MODULO);
            sum += fromRight % 2 == 0 ? digit : digit * 3;
        }
        return sum % MODULO == 0;
    }
}
