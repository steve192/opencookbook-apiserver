package com.sterul.opencookbookapiserver.entities.diary;

public enum DishState {
    /** Tracked while it is cooked. Forgotten after a while if nobody eats from it. */
    COOKING,
    /** Cooked ahead: offered every day until somebody eats from it. */
    KEPT,
    /** Eaten from, or weighed without tracking what went in. */
    FINISHED
}
