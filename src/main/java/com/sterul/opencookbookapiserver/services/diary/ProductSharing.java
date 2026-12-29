package com.sterul.opencookbookapiserver.services.diary;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryProductRepository;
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

    private final DiaryProductRepository products;
    private final DiaryEntryRepository entries;
    private final DishIngredientRepository dishIngredients;
    private final HouseholdMembershipService memberships;
    private final InstanceSettingsService settings;
    private final ProductNames names;

    public ProductSharing(DiaryProductRepository products, DiaryEntryRepository entries, DishIngredientRepository dishIngredients,
            HouseholdMembershipService memberships, InstanceSettingsService settings, ProductNames names) {
        this.products = products;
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

    /** @param households how many entered the same as this product */
    public record Product(DiaryProduct product, Progress progress, int households) {
    }

    /** To be called after somebody entered a barcode. An entry that says what everybody sees already is not kept. */
    void review(String gtin) {
        products.lockBarcode(gtin);
        var known = products.findAllByGtin(gtin);
        var shared = known.stream().filter(DiaryProduct::isShared).findFirst();
        var waiting = new ArrayList<>(known.stream().filter(product -> !product.isShared()).toList());
        shared.ifPresent(product -> {
            var same = agreeingWith(product, waiting).stream().filter(own -> !addsBrand(own, product)).toList();
            replace(same, product);
            waiting.removeAll(same);
        });
        var needed = settings.getProductConfirmations();
        var households = memberships.householdsOfPeople(ownersOf(waiting));
        waiting.stream().map(product -> agreeingWith(product, waiting))
                .filter(same -> households.countDistinct(ownersOf(same)) >= needed)
                .findFirst()
                .ifPresent(same -> share(same, shared.orElseGet(DiaryProduct::new)));
    }

    /** An administrator's decision, whatever the names and the number of households. */
    public void shareNow(Long foodId) {
        var chosen = products.findById(foodId).filter(product -> product.getGtin() != null && !product.isShared())
                .orElseThrow(ElementNotFound::new);
        products.lockBarcode(chosen.getGtin());
        var known = products.findAllByGtin(chosen.getGtin());
        var shared = known.stream().filter(DiaryProduct::isShared).findFirst().orElseGet(DiaryProduct::new);
        shared.describeLike(chosen);
        publish(shared, chosen.getGtin(), known.stream()
                .filter(product -> !product.isShared() && ProductAgreement.sameContent(chosen, product)).toList());
    }

    /** Products waiting for enough households are shared at once where they now have them. */
    public void setConfirmations(int households) {
        settings.setProductConfirmations(households);
        products.findAllByGtinIsNotNullOrderByName().stream().filter(product -> !product.isShared())
                .collect(Collectors.groupingBy(DiaryProduct::getGtin, TreeMap::new, Collectors.counting()))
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
        var entered = new ArrayList<Product>();
        var all = products.findAllByGtinIsNotNullOrderByName();
        var householdsOfOwners = memberships.householdsOfPeople(ownersOf(all.stream().filter(product -> !product.isShared()).toList()));
        all.stream().collect(Collectors.groupingBy(DiaryProduct::getGtin))
                .values().forEach(known -> {
                    known.stream().filter(DiaryProduct::isShared)
                            .forEach(product -> entered.add(new Product(product, Progress.SHARED, 0)));
                    var waiting = new ArrayList<>(known.stream().filter(product -> !product.isShared()).toList());
                    while (!waiting.isEmpty()) {
                        var first = waiting.getFirst();
                        var same = waiting.stream().filter(product -> ProductAgreement.sameContent(first, product)).toList();
                        waiting.removeAll(same);
                        var households = householdsOfOwners.countDistinct(ownersOf(same));
                        entered.add(new Product(first, households >= needed ? Progress.DIFFERENT_NAMES : Progress.WAITING,
                                households));
                    }
                });
        entered.sort(Comparator.comparing(product -> product.product().fullName(), String.CASE_INSENSITIVE_ORDER));
        return entered;
    }

    /**
     * Like a product, a brand is for everybody once enough households entered it, however they spelled it.
     *
     * @param ofBrands products that all have a brand
     * @param isUsable whether somebody sees a product anyway, and so its brand
     * @return the brands in their most frequent spelling, the most frequent brand first
     */
    @Transactional(readOnly = true)
    public List<String> brandsKnownTo(List<DiaryProduct> ofBrands, Predicate<DiaryProduct> isUsable, int limit) {
        var needed = settings.getProductConfirmations();
        var households = memberships.householdsOfPeople(ownersOf(ofBrands.stream().filter(product -> !product.isShared()).toList()));
        var spellings = new ArrayList<>(ofBrands.stream().collect(Collectors.groupingBy(DiaryProduct::getBrand, TreeMap::new, Collectors.toList()))
                .values());
        spellings.sort(Comparator.comparing(List::size, Comparator.reverseOrder()));
        var brands = new ArrayList<String>();
        while (!spellings.isEmpty() && brands.size() < limit) {
            var brand = spellings.getFirst().getFirst().getBrand();
            var same = spellings.stream().filter(spelled -> names.sameBrand(brand, spelled.getFirst().getBrand())).toList();
            spellings.removeAll(same);
            var entered = same.stream().flatMap(List::stream).toList();
            var usable = entered.stream().filter(isUsable).toList();
            var owners = ownersOf(entered.stream().filter(product -> !product.isShared()).toList());
            if (households.countDistinct(owners) >= needed) {
                brands.add(brand);
            } else if (!usable.isEmpty()) {
                brands.add(usable.getFirst().getBrand());
            }
        }
        return brands;
    }

    /** Said by enough households, everybody gets the brand as well. */
    private static boolean addsBrand(DiaryProduct own, DiaryProduct shared) {
        return own.getBrand() != null && shared.getBrand() == null;
    }

    private List<DiaryProduct> agreeingWith(DiaryProduct product, List<DiaryProduct> others) {
        return others.stream()
                .filter(other -> ProductAgreement.sameContent(product, other) && names.alike(product.fullName(), other.fullName()))
                .toList();
    }

    private static Set<Long> ownersOf(List<DiaryProduct> entered) {
        return entered.stream().map(product -> product.getOwner().getUserId()).collect(Collectors.toSet());
    }

    private void share(List<DiaryProduct> same, DiaryProduct shared) {
        shared.describeLike(withMostFrequentName(same));
        publish(shared, same.getFirst().getGtin(), same);
    }

    private void publish(DiaryProduct shared, String gtin, List<DiaryProduct> same) {
        shared.setGtin(gtin);
        log.info("Product {} is now shared with everybody", gtin);
        replace(same, products.saveAndFlush(shared));
    }

    private void replace(List<DiaryProduct> same, DiaryProduct shared) {
        if (!same.isEmpty()) {
            entries.moveToProduct(same, shared);
            dishIngredients.moveToProduct(same, shared);
            products.deleteAll(same);
        }
    }

    private static DiaryProduct withMostFrequentName(List<DiaryProduct> same) {
        var uses = same.stream().collect(Collectors.groupingBy(DiaryProduct::fullName, Collectors.counting()));
        return Collections.max(same, Comparator.comparing(product -> uses.get(product.fullName())));
    }
}
