package com.sterul.opencookbookapiserver.services.ml.ingredientscan;

import java.util.List;

/** @param ingredients the foods the subsystem saw, named in English */
record IngredientScanResult(List<String> ingredients) {
}
