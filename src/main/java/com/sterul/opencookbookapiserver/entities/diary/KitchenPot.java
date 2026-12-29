package com.sterul.opencookbookapiserver.entities.diary;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.ScopedEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** A pot somebody has at home, so nobody weighs it empty twice. A household's members share theirs. */
@Entity
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class KitchenPot extends AuditableEntity implements ScopedEntity {

    @Id
    @SequenceGenerator(name = "kitchen_pot_seq", sequenceName = "kitchen_pot_seq", allocationSize = 1)
    @GeneratedValue(generator = "kitchen_pot_seq")
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CookpalUser owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Household household;

    @Column(nullable = false, length = 60)
    private String name;

    /** Empty. */
    private float grams;
}
