package com.sterul.opencookbookapiserver.services.planning;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sterul.opencookbookapiserver.entities.planning.PlanDraftSlot;

/**
 * What a fill counts as new for each meal.
 *
 * @param seen      per slot, the recipes it must not get again
 * @param allowSeen where only those fit, take one of them; otherwise the fill fails with NOTHING_NEW
 */
public record Novelty(Map<PlanDraftSlot, Set<Long>> seen, boolean allowSeen) {

    /** For fills nobody asked for: nothing left out, and nobody to ask. */
    public static final Novelty ANY = new Novelty(Map.of(), true);

    public Novelty {
        seen = Map.copyOf(seen);
    }

    /**
     * Each slot leaves out what the app saw there and every recipe the slots hold now: one moved to
     * another of them would bring back what the cook is drawing away from.
     *
     * @param seenBySlotId per slot id, the recipes the app showed there
     */
    public static Novelty of(Collection<PlanDraftSlot> slots, Map<Long, Set<Long>> seenBySlotId, boolean allowSeen) {
        var holding = slots.stream()
                .filter(slot -> slot.getRecipe() != null)
                .map(slot -> slot.getRecipe().getId())
                .collect(Collectors.toSet());
        var seen = slots.stream().collect(Collectors.toMap(Function.identity(), slot -> Stream
                .concat(seenBySlotId.getOrDefault(slot.getId(), Set.of()).stream(), holding.stream())
                .collect(Collectors.toSet())));
        return new Novelty(seen, allowSeen);
    }

    boolean isNew(PlanDraftSlot slot, PlanCandidate candidate) {
        return !seen.getOrDefault(slot, Set.of()).contains(candidate.id());
    }
}
