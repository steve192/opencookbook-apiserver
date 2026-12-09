package com.sterul.opencookbookapiserver.entities;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.SequenceGenerator;
import lombok.Data;

@Entity
@Data
public class WeekplanDay extends AuditableEntity implements ScopedEntity {
    @Id
    @SequenceGenerator(name = "weekplan_day_seq", sequenceName = "weekplan_day_seq", allocationSize = 1)
    @GeneratedValue(generator = "weekplan_day_seq")
    private Long id;

    @Column(name = "plan_date")
    private LocalDate planDate;

    /** Exactly one of these is set: a day belongs to a person or to a household, never both. */
    @ManyToOne
    @JsonIgnore
    private CookpalUser owner;

    @ManyToOne
    @JsonIgnore
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Household household;

    // Ordered: the meals of a day are shown, printed and reordered in list order, so the
    // order has to survive a round trip. Without an order column this is a bag and jpa
    // gives no such guarantee - a reorder was written and then read back arbitrarily.
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "weekplan_day_id")
    @OrderColumn(name = "recipe_order")
    private List<WeekplanDayRecipe> recipes;

    /**
     * The day's meals become the planned ones, in order. A planned meal whose requested id is one of the day's
     * meals takes that meal over, so it keeps its id and the shopping items linked to it. Any other id gets a new
     * meal, so no client chooses an id.
     *
     * @param requestedIds the id sent for each planned meal, at the same index; null for a meal planned now
     */
    public void replaceMeals(List<WeekplanDayRecipe> planned, List<String> requestedIds) {
        var stored = recipes.stream().collect(Collectors.toMap(WeekplanDayRecipe::getId, Function.identity()));
        var meals = new ArrayList<WeekplanDayRecipe>();
        for (var index = 0; index < planned.size(); index++) {
            var kept = stored.remove(requestedIds.get(index));
            meals.add(kept == null ? planned.get(index) : kept.takeOver(planned.get(index)));
        }
        recipes.clear();
        recipes.addAll(meals);
    }
}
