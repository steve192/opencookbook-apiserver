package com.sterul.opencookbookapiserver.entities.shopping;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What a list learned from buying one product, under any name: whether it does so at a rhythm, and when to suggest it. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "shopping_regular_one_per_product",
        columnNames = {"list_id", "product_key"}))
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ShoppingRegular {

    @Id
    @SequenceGenerator(name = "shopping_regular_seq", sequenceName = "shopping_regular_seq", allocationSize = 1)
    @GeneratedValue(generator = "shopping_regular_seq")
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ShoppingList list;

    @Column(nullable = false)
    private String productKey;

    /** As it was last bought. */
    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Aisle aisle;

    private String icon;

    /** Null while the purchases make no rhythm. */
    private Long rhythmSeconds;

    private Instant lastBoughtAt;

    /** When its suggestion is first shown; "not now" moves it. Null while muted or without a rhythm. */
    private Instant suggestAt;

    /** Somebody chose not to have it suggested. */
    private boolean muted;

    public Optional<Rhythm> rhythm() {
        return Optional.ofNullable(rhythmSeconds).map(seconds -> new Rhythm(Duration.ofSeconds(seconds), lastBoughtAt));
    }

    /** When a device shows the suggestion, by its own clock; none while muted or without a rhythm. */
    public List<Rhythm.Window> windows() {
        return suggestAt == null ? List.of() : rhythm().map(rhythm -> rhythm.windowsFrom(suggestAt)).orElse(List.of());
    }

    /** @param purchases the product's, newest first, whenever they may have changed; a new rhythm moves the suggestion */
    public void learn(List<ShoppingListEvent> purchases) {
        purchases.stream().findFirst().ifPresent(latest -> {
            name = latest.getName();
            aisle = latest.getAisle();
            icon = latest.getIcon();
        });
        var times = purchases.stream().map(ShoppingListEvent::getAt).toList();
        var learned = Rhythm.of(times);
        var newRhythm = learned.map(rhythm -> rhythm.every().toSeconds()).orElse(null);
        var newLastBoughtAt = times.stream().findFirst().orElse(null);
        if (Objects.equals(newRhythm, rhythmSeconds) && Objects.equals(newLastBoughtAt, lastBoughtAt)) {
            return;
        }
        rhythmSeconds = newRhythm;
        lastBoughtAt = newLastBoughtAt;
        suggestAt = muted ? null : learned.map(Rhythm::suggestFrom).orElse(null);
    }

    /** A regular item of its own for another product, with everything known about this one. */
    public ShoppingRegular asProduct(String otherProductKey) {
        return toBuilder().id(null).productKey(otherProductKey).build();
    }

    /** Suggested again half a rhythm later. */
    public void notNow(Instant now) {
        suggestAt = muted ? null : rhythm().map(rhythm -> now.plus(rhythm.snooze())).orElse(null);
    }

    public void mute(boolean mute) {
        muted = mute;
        suggestAt = mute ? null : rhythm().map(Rhythm::suggestFrom).orElse(null);
    }
}
