package com.sterul.opencookbookapiserver.services.diary;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.repositories.DiaryFoodRepository;
import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.households.HouseholdMembershipService;

/** Products and foods people add to the diary themselves. */
@Service
@Transactional
public class DiaryFoodService {

    private final DiaryFoodRepository foods;
    private final CatalogueService catalogue;
    private final HouseholdMembershipService memberships;
    private final ProductSharing sharing;

    public DiaryFoodService(DiaryFoodRepository foods, CatalogueService catalogue,
            HouseholdMembershipService memberships, ProductSharing sharing) {
        this.foods = foods;
        this.catalogue = catalogue;
        this.memberships = memberships;
        this.sharing = sharing;
    }

    /**
     * @param catalogueFoodId the food it is, whose values it takes; null with values of its own
     * @param nutrients       per 100 of the unit; null for a linked food
     */
    public record Description(String name, Float packageSize, DiaryUnit unit, Long catalogueFoodId, NutrientValues nutrients) {
    }

    /** What a scan finds: their own entry, else their household's, else the one everybody sees. */
    @Transactional(readOnly = true)
    public Optional<DiaryFood> findByBarcode(String gtin, CookpalUser user) {
        var fellows = memberships.fellowMemberIdsOf(user);
        return foods.findAllByGtin(gtin).stream()
                .filter(food -> isUsable(food, user, fellows))
                .min(nearestTo(user));
    }

    /** A product found more than once is listed once, as a scan would find it. */
    @Transactional(readOnly = true)
    public List<DiaryFood> search(String text, int limit, CookpalUser user) {
        var seen = new HashSet<String>();
        return foods.findUsableNamed(literally(text.strip()), user, memberships.fellowMemberIdsOf(user), Limit.of(limit)).stream()
                .filter(food -> food.getGtin() == null || seen.add(food.getGtin()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DiaryFood> enteredBy(CookpalUser user) {
        return foods.findAllByOwnerOrderByName(user);
    }

    Optional<DiaryFood> findUsable(Long id, CookpalUser user) {
        return foods.findById(id).filter(food -> isUsable(food, user, memberships.fellowMemberIdsOf(user)));
    }

    /** Their own entry for a barcode, which from now on is what their scans find. */
    public DiaryFood enterProduct(String gtin, Description description, CookpalUser user) {
        // Sent twice at once, both would find nothing yet.
        foods.lockBarcode(gtin);
        var food = foods.findByGtinAndOwner(gtin, user).orElseGet(DiaryFood::new);
        food.setGtin(gtin);
        return save(food, description, user);
    }

    public DiaryFood add(Description description, CookpalUser user) {
        return save(new DiaryFood(), description, user);
    }

    public DiaryFood update(Long id, Description description, CookpalUser user) {
        var food = foods.findByIdAndOwner(id, user).orElseThrow(ElementNotFound::new);
        if (food.getGtin() != null) {
            foods.lockBarcode(food.getGtin());
        }
        return save(food, description, user);
    }

    public void delete(Long id, CookpalUser user) {
        foods.delete(foods.findByIdAndOwner(id, user).orElseThrow(ElementNotFound::new));
    }

    private DiaryFood save(DiaryFood food, Description description, CookpalUser user) {
        food.setOwner(user);
        food.setName(description.name().strip());
        food.setPackageSize(description.packageSize());
        food.setUnit(description.unit());
        food.setCatalogueFood(description.catalogueFoodId() == null ? null : catalogue.getFood(description.catalogueFoodId()));
        food.setOwnNutrients(description.nutrients());
        var saved = foods.saveAndFlush(food);
        if (saved.getGtin() == null) {
            return saved;
        }
        sharing.review(saved.getGtin());
        return findByBarcode(saved.getGtin(), user).orElseThrow();
    }

    private static boolean isUsable(DiaryFood food, CookpalUser user, Set<Long> fellows) {
        return food.isShared() || isOwn(food, user) || fellows.contains(food.getOwner().getUserId());
    }

    /** Theirs, then their household's latest, then everybody's. */
    private static Comparator<DiaryFood> nearestTo(CookpalUser user) {
        return Comparator.<DiaryFood, Boolean>comparing(DiaryFood::isShared)
                .thenComparing(food -> !food.isShared() && !isOwn(food, user))
                .thenComparing(DiaryFood::getLastChange, Comparator.reverseOrder());
    }

    private static boolean isOwn(DiaryFood food, CookpalUser user) {
        return food.getOwner().getUserId().equals(user.getUserId());
    }

    private static String literally(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
