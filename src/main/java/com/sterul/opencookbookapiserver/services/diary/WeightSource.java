package com.sterul.opencookbookapiserver.services.diary;

/** How the weight of a pot is known, the best first. */
public enum WeightSource {
    /** This time, by somebody who cooked or ate it. */
    WEIGHED,
    /** One food in water: its cooked version is known. */
    PLAIN_FOOD,
    /** The usual weight of a serving when this recipe was weighed before. */
    LIKE_LAST_TIME,
    /** From what its ingredients lose or take up when cooked. */
    ESTIMATED
}
