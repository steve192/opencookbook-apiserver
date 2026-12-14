package com.sterul.opencookbookapiserver.repositories.projections;

/** How many sign ins last sent one API level. */
public interface ApiLevelCount {

    Integer getLevel();

    long getSignIns();
}
