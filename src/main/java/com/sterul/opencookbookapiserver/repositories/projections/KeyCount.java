package com.sterul.opencookbookapiserver.repositories.projections;

/** One group of a grouped count: a host, an action, a list id. */
public interface KeyCount {

    String getKey();

    long getCount();
}
