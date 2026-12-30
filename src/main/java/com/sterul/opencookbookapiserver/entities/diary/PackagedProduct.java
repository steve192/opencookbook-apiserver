package com.sterul.opencookbookapiserver.entities.diary;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/** A bought product that went into a dish, wherever its values are from. */
public interface PackagedProduct {

    /** With its brand, for where there is only one line. */
    String fullName();

    /** In {@link #getUnit()}; null where nobody said. */
    Float getPackageSize();

    /** How people usually have it; null where nobody said. */
    PortionSize getPortion();

    /** What the values are for 100 of: GRAM or MILLILITRE. */
    DiaryUnit getUnit();

    /** The plain food it is, whose values it then has; null for one with values of its own. */
    CatalogueFood getCatalogueFood();

    /** Null for one linked to a plain food. */
    NutrientValues getOwnNutrients();

    /** Per 100 g or ml, its own or the linked food's. */
    NutrientValues nutrients();
}
