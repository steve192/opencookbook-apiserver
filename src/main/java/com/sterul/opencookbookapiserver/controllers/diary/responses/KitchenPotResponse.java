package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.sterul.opencookbookapiserver.entities.diary.KitchenPot;

/** @param grams empty */
public record KitchenPotResponse(Long id, String name, float grams) {

    public static KitchenPotResponse of(KitchenPot pot) {
        return new KitchenPotResponse(pot.getId(), pot.getName(), pot.getGrams());
    }
}
