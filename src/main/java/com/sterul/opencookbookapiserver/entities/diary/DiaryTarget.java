package com.sterul.opencookbookapiserver.entities.diary;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** What somebody wants to eat in a day, from a day on. Whoever just keeps track has no numbers here. */
@Entity
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class DiaryTarget extends AuditableEntity {

    @Id
    @SequenceGenerator(name = "diary_target_seq", sequenceName = "diary_target_seq", allocationSize = 1)
    @GeneratedValue(generator = "diary_target_seq")
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate validFrom;

    private Integer energyKcal;

    /** Grams, like the other two. */
    private Integer protein;

    private Integer carbohydrates;

    private Integer fat;

    /** Null where the day isn't divided. */
    @Embedded
    private MealShares mealShares;

    /** How much more Saturday and Sunday get than the other days, whose share shrinks so the week stays the same. */
    private int weekendExtraPercent;
}
