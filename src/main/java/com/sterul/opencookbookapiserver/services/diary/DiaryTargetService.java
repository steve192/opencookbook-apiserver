package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.DiaryTarget;
import com.sterul.opencookbookapiserver.repositories.DiaryTargetRepository;

/** What somebody wants to eat in a day. A change counts from its day on, so past days keep their target. */
@Service
@Transactional
public class DiaryTargetService {

    /** Less is for programmes with medical support, not for an app. */
    public static final int LOWEST_ENERGY_KCAL = 1200;

    private final DiaryTargetRepository targets;

    public DiaryTargetService(DiaryTargetRepository targets) {
        this.targets = targets;
    }

    /** Null in all of them for somebody who just keeps track. */
    public record Goal(Integer energyKcal, Integer protein, Integer carbohydrates, Integer fat) {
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
        return targets.save(target);
    }
}
