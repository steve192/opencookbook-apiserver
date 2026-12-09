package com.sterul.opencookbookapiserver.entities.shopping;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** One name on one list. Deleting leaves a tombstone, so devices that synced earlier hear of it. */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class ShoppingItem extends AuditableEntity {

    public static final String SPEC_SEPARATOR = " + ";

    /** Undone within this long, a change was a slip and leaves no trace in the list's history. */
    private static final Duration SLIP = Duration.ofMinutes(2);

    private static final Pattern SPEC_PARTS = Pattern.compile(Pattern.quote(SPEC_SEPARATOR));

    /** What an item still is for once a meal is taken back. */
    public record Remainder(String spec, List<ItemSource> sources) {

        public boolean isNothingLeft() {
            return spec == null && sources.isEmpty();
        }
    }

    @Id
    @EqualsAndHashCode.Include
    private String id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ShoppingList list;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String nameKey;

    private String spec;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Aisle aisle;

    /** Chosen by a person, so it is never re-derived from the name. */
    private boolean aisleManual;

    /** Shown first within its aisle until bought. */
    private boolean prioritized;

    private String icon;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ItemStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CookpalUser addedBy;

    private Instant boughtAt;

    /** When it was last put on the list: added, asked for again, or brought back from recently bought. */
    @Column(nullable = false)
    private Instant addedAt;

    /** When it last went onto the list from not being on it; asking for more does not move it. */
    @Column(nullable = false)
    private Instant listedAt;

    private long version;

    private boolean deleted;

    @ElementCollection
    @CollectionTable(name = "shopping_item_source", joinColumns = @JoinColumn(name = "shopping_item_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @Builder.Default
    private List<ItemSource> sources = new ArrayList<>();

    public boolean isActive() {
        return !deleted && status == ItemStatus.ACTIVE;
    }

    /** Adding a name that is already on the list asks for more of it. */
    public void addMore(String moreSpec, List<ItemSource> moreSources, Instant at) {
        spec = joinSpecs(spec, moreSpec);
        sources.addAll(moreSources);
        addedAt = at;
    }

    /** Adding a recently bought name puts it back with only what is asked for now. */
    public void reactivate(String newSpec, List<ItemSource> newSources, Instant at) {
        unbuy();
        spec = blankToNull(newSpec);
        addedAt = at;
        sources.clear();
        sources.addAll(newSources);
        listedAt = at;
    }

    /** Brought back right after the tick: it has been on the list all along, so what is asked now comes on top. */
    public void takeBack(String moreSpec, List<ItemSource> moreSources, Instant at) {
        unbuy();
        addMore(moreSpec, moreSources, at);
    }

    private void unbuy() {
        status = ItemStatus.ACTIVE;
        boughtAt = null;
    }

    /**
     * What is left once a meal's sources and their parts of the spec are taken back. Empty when the item is not
     * for that meal, or when one of its parts is no longer in the spec: summed with another meal's in one import,
     * or edited by hand.
     */
    public Optional<Remainder> without(String mealId) {
        var taken = sources.stream().filter(source -> mealId.equals(source.getMealId())).toList();
        if (taken.isEmpty()) {
            return Optional.empty();
        }
        var parts = new ArrayList<>(specParts(spec));
        for (var source : taken) {
            var part = specParts(source.getSpec());
            var at = Collections.indexOfSubList(parts, part);
            if (at < 0) {
                return Optional.empty();
            }
            parts.subList(at, at + part.size()).clear();
        }
        return Optional.of(new Remainder(parts.isEmpty() ? null : String.join(SPEC_SEPARATOR, parts),
                sources.stream().filter(source -> !mealId.equals(source.getMealId())).toList()));
    }

    public void keep(Remainder rest) {
        spec = rest.spec();
        sources.clear();
        sources.addAll(rest.sources());
    }

    public boolean wasJustListed(Instant at) {
        return isSlip(listedAt, at);
    }

    public boolean wasJustBought(Instant at) {
        return status == ItemStatus.BOUGHT && boughtAt != null && isSlip(boughtAt, at);
    }

    public void replaceSpec(String newSpec) {
        spec = blankToNull(newSpec);
    }

    public void rename(String newName, String newNameKey) {
        name = newName;
        nameKey = newNameKey;
    }

    public void buy(Instant at) {
        status = ItemStatus.BOUGHT;
        boughtAt = at;
        prioritized = false;
    }

    /** @param shownIcon null shows the aisle's icon */
    public void place(Aisle derived, String shownIcon) {
        aisle = derived;
        icon = shownIcon;
    }

    public void placeManually(Aisle chosen) {
        aisle = chosen;
        aisleManual = true;
    }

    public void delete() {
        deleted = true;
    }

    private static List<String> specParts(String spec) {
        return isBlank(spec) ? List.of()
                : SPEC_PARTS.splitAsStream(spec).map(String::strip).filter(part -> !part.isEmpty()).toList();
    }

    /** An offline device may date a change before {@code from}; that is no slip. */
    private static boolean isSlip(Instant from, Instant to) {
        return !to.isBefore(from) && Duration.between(from, to).compareTo(SLIP) < 0;
    }

    private static String joinSpecs(String first, String second) {
        if (isBlank(first)) {
            return blankToNull(second);
        }
        return isBlank(second) ? first : first + SPEC_SEPARATOR + second;
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value.strip();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
