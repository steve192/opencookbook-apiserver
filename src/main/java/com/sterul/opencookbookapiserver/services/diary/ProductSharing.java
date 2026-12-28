package com.sterul.opencookbookapiserver.services.diary;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryFoodRepository;
import com.sterul.opencookbookapiserver.repositories.DishIngredientRepository;
import com.sterul.opencookbookapiserver.services.catalogue.matching.ProductNames;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.households.HouseholdMembershipService;
import com.sterul.opencookbookapiserver.services.instance.InstanceSettingsService;

import lombok.extern.slf4j.Slf4j;

/**
 * Decides when a product is shared with everybody: once people of enough different households entered the same for its
 * barcode, without seeing each other's entry. Their entries are then replaced by one that carries nobody's name.
 */
@Service
@Transactional
@Slf4j
public class ProductSharing {

    private final DiaryFoodRepository foods;
    private final DiaryEntryRepository entries;
    private final DishIngredientRepository dishIngredients;
    private final HouseholdMembershipService memberships;
    private final InstanceSettingsService settings;
    private final ProductNames names;

    public ProductSharing(DiaryFoodRepository foods, DiaryEntryRepository entries, DishIngredientRepository dishIngredients,
            HouseholdMembershipService memberships, InstanceSettingsService settings, ProductNames names) {
        this.foods = foods;
        this.entries = entries;
        this.dishIngredients = dishIngredients;
        this.memberships = memberships;
        this.settings = settings;
        this.names = names;
    }

    public enum Progress {
        WAITING,
        /** Enough households agree on what it holds, but not on what it is called. */
        DIFFERENT_NAMES,
        SHARED
    }

    /** @param households how many entered the same as this food */
    public record Product(DiaryFood food, Progress progress, int households) {
    }

    /** To be called after somebody entered a barcode. An entry that says what everybody sees already is not kept. */
    void review(String gtin) {
        foods.lockBarcode(gtin);
        var known = foods.findAllByGtin(gtin);
        var shared = known.stream().filter(DiaryFood::isShared).findFirst();
        var waiting = new ArrayList<>(known.stream().filter(food -> !food.isShared()).toList());
        shared.ifPresent(food -> {
            var same = agreeingWith(food, waiting);
            replace(same, food);
            waiting.removeAll(same);
        });
        var needed = settings.getProductConfirmations();
        var households = memberships.householdsOfPeople(ownersOf(waiting));
        waiting.stream().map(food -> agreeingWith(food, waiting))
                .filter(same -> households.countDistinct(ownersOf(same)) >= needed)
                .findFirst()
                .ifPresent(same -> share(same, shared.orElseGet(DiaryFood::new)));
    }

    /** An administrator's decision, whatever the names and the number of households. */
    public void shareNow(Long foodId) {
        var chosen = foods.findById(foodId).filter(food -> food.getGtin() != null && !food.isShared())
                .orElseThrow(ElementNotFound::new);
        foods.lockBarcode(chosen.getGtin());
        var known = foods.findAllByGtin(chosen.getGtin());
        var shared = known.stream().filter(DiaryFood::isShared).findFirst().orElseGet(DiaryFood::new);
        shared.describeLike(chosen);
        publish(shared, chosen.getGtin(), known.stream()
                .filter(food -> !food.isShared() && ProductAgreement.sameContent(chosen, food)).toList());
    }

    /** Products waiting for enough households are shared at once where they now have them. */
    public void setConfirmations(int households) {
        settings.setProductConfirmations(households);
        foods.findAllByGtinIsNotNullOrderByName().stream().filter(food -> !food.isShared())
                .collect(Collectors.groupingBy(DiaryFood::getGtin, TreeMap::new, Collectors.counting()))
                .forEach((gtin, entered) -> {
                    if (entered >= households) {
                        review(gtin);
                    }
                });
    }

    /** One per barcode and different content; never whose they are. */
    @Transactional(readOnly = true)
    public List<Product> products() {
        var needed = settings.getProductConfirmations();
        var products = new ArrayList<Product>();
        var all = foods.findAllByGtinIsNotNullOrderByName();
        var householdsOfOwners = memberships.householdsOfPeople(ownersOf(all.stream().filter(food -> !food.isShared()).toList()));
        all.stream().collect(Collectors.groupingBy(DiaryFood::getGtin))
                .values().forEach(known -> {
                    known.stream().filter(DiaryFood::isShared)
                            .forEach(food -> products.add(new Product(food, Progress.SHARED, 0)));
                    var waiting = new ArrayList<>(known.stream().filter(food -> !food.isShared()).toList());
                    while (!waiting.isEmpty()) {
                        var first = waiting.getFirst();
                        var same = waiting.stream().filter(food -> ProductAgreement.sameContent(first, food)).toList();
                        waiting.removeAll(same);
                        var households = householdsOfOwners.countDistinct(ownersOf(same));
                        products.add(new Product(first, households >= needed ? Progress.DIFFERENT_NAMES : Progress.WAITING,
                                households));
                    }
                });
        products.sort(Comparator.comparing(product -> product.food().getName(), String.CASE_INSENSITIVE_ORDER));
        return products;
    }

    private List<DiaryFood> agreeingWith(DiaryFood food, List<DiaryFood> others) {
        return others.stream()
                .filter(other -> ProductAgreement.sameContent(food, other) && names.alike(food.getName(), other.getName()))
                .toList();
    }

    private static Set<Long> ownersOf(List<DiaryFood> entered) {
        return entered.stream().map(food -> food.getOwner().getUserId()).collect(Collectors.toSet());
    }

    private void share(List<DiaryFood> same, DiaryFood shared) {
        shared.describeLike(withMostFrequentName(same));
        publish(shared, same.getFirst().getGtin(), same);
    }

    private void publish(DiaryFood shared, String gtin, List<DiaryFood> same) {
        shared.setGtin(gtin);
        log.info("Product {} is now shared with everybody", gtin);
        replace(same, foods.saveAndFlush(shared));
    }

    private void replace(List<DiaryFood> same, DiaryFood shared) {
        if (!same.isEmpty()) {
            entries.moveToFood(same, shared);
            dishIngredients.moveToFood(same, shared);
            foods.deleteAll(same);
        }
    }

    private static DiaryFood withMostFrequentName(List<DiaryFood> same) {
        var uses = same.stream().collect(Collectors.groupingBy(DiaryFood::getName, Collectors.counting()));
        return Collections.max(same, Comparator.comparing(food -> uses.get(food.getName())));
    }
}
