package com.sterul.opencookbookapiserver.entities.recipe;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** Recipes one person put together, by hand or by a rule. They may be of any cookbook that person can read. */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class RecipeCollection extends AuditableEntity {
    @Id
    @SequenceGenerator(name = "recipe_collection_seq", sequenceName = "recipe_collection_seq", allocationSize = 1)
    @GeneratedValue(generator = "recipe_collection_seq")
    @EqualsAndHashCode.Include
    private Long id;

    private String title;

    @ManyToOne
    private CookpalUser owner;

    @Builder.Default
    private boolean onStartPage = true;

    /** Null for one filled by hand. */
    @JdbcTypeCode(SqlTypes.JSON)
    private CollectionRule rule;

    /** Empty with a rule. May hold recipes the owner cannot read any more: they come back with the access. */
    @ElementCollection
    @CollectionTable(name = "recipe_collection_recipe", joinColumns = @JoinColumn(name = "collection_id"))
    @Column(name = "recipe_id")
    @Builder.Default
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Set<Long> recipeIds = new HashSet<>();

    /** The owner's households not to show it in. */
    @ElementCollection
    @CollectionTable(name = "recipe_collection_hidden_in", joinColumns = @JoinColumn(name = "collection_id"))
    @Column(name = "household_id")
    @Builder.Default
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Set<String> hiddenInHouseholdIds = new HashSet<>();

    public boolean isAutomatic() {
        return rule != null;
    }

    public boolean isOwnedBy(CookpalUser user) {
        return owner.getUserId().equals(user.getUserId());
    }
}
