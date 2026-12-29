package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.DiaryTarget;
import com.sterul.opencookbookapiserver.entities.diary.MealShares;
import com.sterul.opencookbookapiserver.repositories.DiaryTargetRepository;

/** What somebody wants to eat in a day. A change counts from its day on, so past days keep their target. */
@Service
@Transactional
public class DiaryTargetService {

    /** Less is for programmes with medical support, not for an app. */
    public static final int LOWEST_ENERGY_KCAL = 1200;

    private static final int DAYS_OF_THE_WEEK = 7;
    private static final int DAYS_OF_THE_WEEKEND = 2;

    private final DiaryTargetRepository targets;

    public DiaryTargetService(DiaryTargetRepository targets) {
        this.targets = targets;
    }

    /**
     * The amounts are null for somebody who just keeps track.
     *
     * @param mealShares null where the day isn't divided
     */
    public record Goal(Integer energyKcal, Integer protein, Integer carbohydrates, Integer fat, MealShares mealShares,
            int weekendExtraPercent) {
    }

    /** What is left for Monday to Friday, so a week with more at the weekend adds up to seven average days. */
    public static long weekdayEnergyKcal(int averageKcal, int weekendExtraPercent) {
        return Math.round(averageKcal * DAYS_OF_THE_WEEK / (DAYS_OF_THE_WEEK + DAYS_OF_THE_WEEKEND * weekendExtraPercent / 100.0));
    }

    /** Oldest first. */
    @Transactional(readOnly = true)
    public List<DiaryTarget> all(CookpalUser user) {
        return targets.findAllByUserIdOrderByValidFrom(user.getUserId());
    }

    public DiaryTarget set(LocalDate validFrom, Goal goal, CookpalUser user) {
        var target = targets.findByUserIdAndValidFrom(user.getUserId(), validFrom).orElseGet(DiaryTarget::new);
        target.setUserId(user.getUserId());
        target.setValidFrom(validFrom);
        target.setEnergyKcal(goal.energyKcal());
        target.setProtein(goal.protein());
        target.setCarbohydrates(goal.carbohydrates());
        target.setFat(goal.fat());
        target.setMealShares(goal.mealShares());
        target.setWeekendExtraPercent(goal.weekendExtraPercent());
        return targets.save(target);
    }
}
