package com.sterul.opencookbookapiserver.services.diary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;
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
        var isEnough = enoughHouseholdsOf(waiting);
        shared.ifPresent(product -> {
            var same = agreeingWith(product, waiting);
            waiting.removeAll(same);
            var branded = same.stream().filter(own -> addsBrand(own, product)).toList();
            firstAgreed(branded, isEnough).map(ProductSharing::withMostFrequentName).ifPresent(named -> {
                product.setBrand(named.getBrand());
                product.setName(named.getName());
            });
            takeAgreedSizes(product, same, isEnough);
            replace(same, product);
        });
        firstAgreed(waiting, isEnough).ifPresent(same -> {
            var product = shared.orElseGet(DiaryProduct::new);
            product.describeLike(withMostFrequentName(same));
            takeAgreedSizes(product, same, isEnough);
            publish(product, gtin, same);
        });
    }

    private Predicate<List<DiaryProduct>> enoughHouseholdsOf(List<DiaryProduct> waiting) {
        var needed = settings.getProductConfirmations();
        var households = memberships.householdsOfPeople(ownersOf(waiting));
        return same -> households.countDistinct(ownersOf(same)) >= needed;
    }

    private Optional<List<DiaryProduct>> firstAgreed(List<DiaryProduct> waiting, Predicate<List<DiaryProduct>> isEnough) {
        return waiting.stream().map(product -> agreeingWith(product, waiting)).filter(isEnough).findFirst();
    }

    /** People weigh a piece themselves, so what one of them says is not yet true for everybody. */
    private static void takeAgreedSizes(DiaryProduct shared, List<DiaryProduct> same, Predicate<List<DiaryProduct>> isEnough) {
        shared.setSizes(agreed(same, DiaryProduct::getPackageSize, isEnough).orElse(shared.getPackageSize()),
                agreed(same, DiaryProduct::getPortion, isEnough).orElse(shared.getPortion()));
    }

    private static <T> Optional<T> agreed(List<DiaryProduct> same, Function<DiaryProduct, T> said, Predicate<List<DiaryProduct>> isEnough) {
        return same.stream().filter(product -> said.apply(product) != null).collect(Collectors.groupingBy(said)).values().stream()
                .filter(isEnough).max(Comparator.comparing(List::size)).map(saying -> said.apply(saying.getFirst()));
    }

    /** An administrator's decision, whatever the names and the number of households. */
    public void shareNow(Long foodId) {
        var chosen = products.findLocked(foodId).filter(product -> product.getGtin() != null && !product.isShared())
                .orElseThrow(ElementNotFound::new);
        var known = products.findAllByGtin(chosen.getGtin());
        var shared = known.stream().filter(DiaryProduct::isShared).findFirst().orElseGet(DiaryProduct::new);
        shared.describeLike(chosen);
        takeAgreedSizes(shared, List.of(chosen), same -> true);
        publish(shared, chosen.getGtin(), known.stream()
                .filter(product -> !product.isShared() && ProductAgreement.sameContent(chosen, product)).toList());
    }

    /**
     * An administrator's decision, which holds until enough households say something else. Whoever changed only one of
     * the sizes never said the other, so theirs is corrected too.
     */
    public void setSizes(Long foodId, Float packageSize, PortionSize portion) {
        var shared = findShared(foodId);
        var same = agreeingWith(shared, products.findAllByGtin(shared.getGtin()).stream().filter(product -> !product.isShared()).toList());
        same.forEach(own -> own.setSizes(
                Objects.equals(own.getPackageSize(), shared.getPackageSize()) ? packageSize : own.getPackageSize(),
                Objects.equals(own.getPortion(), shared.getPortion()) ? portion : own.getPortion()));
        shared.setSizes(packageSize, portion);
        replace(same, products.saveAndFlush(shared));
    }

    /** What people ate stays in their diaries, and so does an entry of their own for the barcode. */
    public void deleteShared(Long foodId) {
        products.delete(findShared(foodId));
    }

    private DiaryProduct findShared(Long foodId) {
        return products.findLocked(foodId).filter(DiaryProduct::isShared).orElseThrow(ElementNotFound::new);
    }

    /** Products waiting for enough households are shared at once where they now have them. */
    public void setConfirmations(int households) {
        settings.setProductConfirmations(households);
        products.findGtinsEnteredBy(households).forEach(this::review);
    }

    /** One per barcode, different content and different sizes; never whose they are. */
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
                    // Of these only a size or the brand is waiting, and each size for itself.
                    known.stream().filter(DiaryProduct::isShared).map(product -> agreeingWith(product, waiting)).toList().forEach(same -> {
                        waiting.removeAll(same);
                        bySizes(same).forEach(alike -> entered.add(new Product(alike.getFirst(), Progress.WAITING,
                                householdsOfOwners.countDistinct(ownersOf(alike)))));
                    });
                    while (!waiting.isEmpty()) {
                        var first = waiting.getFirst();
                        var same = waiting.stream().filter(product -> ProductAgreement.sameContent(first, product)).toList();
                        waiting.removeAll(same);
                        var households = householdsOfOwners.countDistinct(ownersOf(same));
                        var progress = households >= needed ? Progress.DIFFERENT_NAMES : Progress.WAITING;
                        bySizes(same).forEach(alike -> entered.add(new Product(alike.getFirst(), progress, households)));
                    }
                });
        entered.sort(Comparator.comparing(product -> product.product().fullName(), String.CASE_INSENSITIVE_ORDER));
        return entered;
    }

    private static Collection<List<DiaryProduct>> bySizes(List<DiaryProduct> same) {
        return same.stream().collect(Collectors.groupingBy(product -> Arrays.asList(product.getPackageSize(), product.getPortion()))).values();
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

    private static boolean saysMore(DiaryProduct own, DiaryProduct shared) {
        return addsBrand(own, shared) || saysOther(own.getPackageSize(), shared.getPackageSize())
                || saysOther(own.getPortion(), shared.getPortion());
    }

    private static boolean saysOther(Object own, Object shared) {
        return own != null && !own.equals(shared);
    }

    private List<DiaryProduct> agreeingWith(DiaryProduct product, List<DiaryProduct> others) {
        return others.stream()
                .filter(other -> ProductAgreement.sameContent(product, other) && names.alike(product.fullName(), other.fullName()))
                .toList();
    }

    private static Set<Long> ownersOf(List<DiaryProduct> entered) {
        return entered.stream().map(product -> product.getOwner().getUserId()).collect(Collectors.toSet());
    }

    private void publish(DiaryProduct shared, String gtin, List<DiaryProduct> same) {
        shared.setGtin(gtin);
        log.info("Product {} is now shared with everybody", gtin);
        replace(same, products.saveAndFlush(shared));
    }

    /** Somebody who said more than the shared one does keeps theirs, for themselves and their household. */
    private void replace(List<DiaryProduct> same, DiaryProduct shared) {
        var replaced = same.stream().filter(own -> !saysMore(own, shared)).toList();
        if (!replaced.isEmpty()) {
            entries.moveToProduct(replaced, shared);
            dishIngredients.moveToProduct(replaced, shared);
            products.deleteAll(replaced);
        }
    }

    private static DiaryProduct withMostFrequentName(List<DiaryProduct> same) {
        var uses = same.stream().collect(Collectors.groupingBy(DiaryProduct::fullName, Collectors.counting()));
        return Collections.max(same, Comparator.comparing(product -> uses.get(product.fullName())));
    }
}
