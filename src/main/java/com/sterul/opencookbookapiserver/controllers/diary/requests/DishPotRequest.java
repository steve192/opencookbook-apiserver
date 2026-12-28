package com.sterul.opencookbookapiserver.controllers.diary.requests;

/** @param potId null where nobody knows the pot */
public record DishPotRequest(Long potId) {
}
