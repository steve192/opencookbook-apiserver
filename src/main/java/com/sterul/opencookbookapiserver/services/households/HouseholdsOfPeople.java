package com.sterul.opencookbookapiserver.services.households;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** @param byMember household ids; without an entry for somebody in none */
public record HouseholdsOfPeople(Map<Long, Set<String>> byMember) {

    /** How many households these people are from. Whoever is in none counts as one, whoever is in two joins them. */
    public int countDistinct(Collection<Long> userIds) {
        var distinct = new ArrayList<Set<String>>();
        var alone = 0;
        for (var userId : new HashSet<>(userIds)) {
            var households = byMember.get(userId);
            if (households == null) {
                alone++;
                continue;
            }
            var joined = distinct.stream().filter(known -> !Collections.disjoint(known, households)).toList();
            distinct.removeAll(joined);
            var merged = new HashSet<>(households);
            joined.forEach(merged::addAll);
            distinct.add(merged);
        }
        return distinct.size() + alone;
    }
}
