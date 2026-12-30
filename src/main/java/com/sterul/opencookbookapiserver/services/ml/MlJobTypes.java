package com.sterul.opencookbookapiserver.services.ml;

/** The subsystem's names for the kinds of work this server hands over. */
public final class MlJobTypes {

    public static final String RECIPE_OCR = "recipe_ocr";
    public static final String INGREDIENT_SCAN = "ingredient_scan";
    public static final String NUTRITION_LABEL = "nutrition_label";
    public static final String PACKAGE_FRONT = "package_front";

    private MlJobTypes() {
    }
}
