package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.KitchenPot;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.KitchenPotRepository;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

/** The pots people cook in and what they weigh empty. */
@Service
@Transactional
public class KitchenPots {

    private static final int MOST_KEPT = 50;

    private final KitchenPotRepository pots;

    public KitchenPots(KitchenPotRepository pots) {
        this.pots = pots;
    }

    /** @param plans every plan the person can see, their own first */
    @Transactional(readOnly = true)
    public List<KitchenPot> of(CookpalUser user, List<PlanScope> plans) {
        return pots.findOf(user, HomeDishes.householdsOf(plans));
    }

    public KitchenPot add(String name, float grams, CookpalUser user, List<PlanScope> plans) {
        if (of(user, plans).size() >= MOST_KEPT) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Too many pots");
        }
        var pot = new KitchenPot();
        HomeDishes.homeOf(plans).assignTo(pot);
        pot.setName(name.strip());
        pot.setGrams(grams);
        return pots.save(pot);
    }

    public void delete(Long id, CookpalUser user, List<PlanScope> plans) {
        pots.delete(get(id, user, plans));
    }

    KitchenPot get(Long id, CookpalUser user, List<PlanScope> plans) {
        return pots.findOneOf(id, user, HomeDishes.householdsOf(plans)).orElseThrow(ElementNotFound::new);
    }
}
