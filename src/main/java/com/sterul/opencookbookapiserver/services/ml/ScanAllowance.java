package com.sterul.opencookbookapiserver.services.ml;

import java.util.Set;
import java.util.stream.Stream;

/** Kinds of scans that use up the same daily allowance. */
public enum ScanAllowance {

    /** Recipes and ingredients. */
    SCANS(MlJobTypes.RECIPE_OCR, MlJobTypes.INGREDIENT_SCAN),
    /** Nutrition tables and fronts of packages. */
    PACKAGES(MlJobTypes.NUTRITION_LABEL, MlJobTypes.PACKAGE_FRONT);

    private final Set<String> jobTypes;

    ScanAllowance(String... jobTypes) {
        this.jobTypes = Set.of(jobTypes);
    }

    public Set<String> jobTypes() {
        return jobTypes;
    }

    public static ScanAllowance of(String jobType) {
        return Stream.of(values()).filter(allowance -> allowance.jobTypes.contains(jobType)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No allowance for " + jobType));
    }
}
