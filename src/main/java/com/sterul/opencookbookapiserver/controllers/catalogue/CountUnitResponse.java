package com.sterul.opencookbookapiserver.controllers.catalogue;

import java.util.List;

import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;

/**
 * A unit whose weight depends on the food.
 *
 * @param sizeOf    the unit it is a large or small one of; null for an ordinary one
 * @param isPackage whether one is as big as the package of a product
 * @param words     in every language
 */
public record CountUnitResponse(String key, String sizeOf, boolean isPackage, List<String> words) {

    static CountUnitResponse of(UnitLexicon.CountUnit counted) {
        var unit = counted.unit();
        return new CountUnitResponse(unit.key(), unit.sizeOf(), unit.isPackage(), counted.words());
    }
}
