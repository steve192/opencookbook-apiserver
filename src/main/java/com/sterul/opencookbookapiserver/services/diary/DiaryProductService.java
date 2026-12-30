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
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.repositories.DiaryProductRepository;
import com.sterul.opencookbookapiserver.repositories.SqlLike;
import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.households.HouseholdMembershipService;

/** Products people add to the diary themselves, with or without a barcode. */
@Service
@Transactional(readOnly = true)
public class DiaryProductService {

    private final DiaryProductRepository products;
    private final CatalogueService catalogue;
    private final HouseholdMembershipService memberships;
    private final ProductSharing sharing;

    public DiaryProductService(DiaryProductRepository products, CatalogueService catalogue,
            HouseholdMembershipService memberships, ProductSharing sharing) {
        this.products = products;
        this.catalogue = catalogue;
        this.memberships = memberships;
        this.sharing = sharing;
    }

    /**
     * @param brand           null where nobody said
     * @param keepsBrand      for an app that can't say one: the product keeps what it has
     * @param catalogueFoodId the food it is, whose values it takes; null with values of its own
     * @param nutrients       per 100 of the unit; null for one linked to a food
     */
    public record Description(String brand, boolean keepsBrand, String name, Float packageSize, DiaryUnit unit, Long catalogueFoodId,
            NutrientValues nutrients) {
    }

    /** What a scan finds: their own entry, else their household's, else the one everybody sees. */
    public Optional<DiaryProduct> findByBarcode(String gtin, CookpalUser user) {
        var fellows = memberships.fellowMemberIdsOf(user);
        return products.findAllByGtin(gtin).stream()
                .filter(product -> isUsable(product, user, fellows))
                .min(nearestTo(user));
    }

    /** A product found more than once is listed once, as a scan would find it. */
    public List<DiaryProduct> search(String text, int limit, CookpalUser user) {
        var seen = new HashSet<String>();
        return products.findUsableNamed(SqlLike.literally(text.strip()), user, memberships.fellowMemberIdsOf(user), Limit.of(limit)).stream()
                .filter(product -> product.getGtin() == null || seen.add(product.getGtin()))
                .toList();
    }

    /** Brands to choose from while typing one: their own and their fellows', and those enough households entered. */
    public List<String> brands(String text, int limit, CookpalUser user) {
        var fellows = memberships.fellowMemberIdsOf(user);
        return sharing.brandsKnownTo(products.findAllOfBrandsNamed(SqlLike.literally(text.strip())),
                product -> isUsable(product, user, fellows), limit);
    }

    public List<DiaryProduct> enteredBy(CookpalUser user) {
        return products.findAllByOwnerOrderByName(user);
    }

    public Optional<DiaryProduct> findUsable(Long id, CookpalUser user) {
        return products.findById(id).filter(product -> isUsable(product, user, memberships.fellowMemberIdsOf(user)));
    }

    /** Their own entry for a barcode, which from now on is what their scans find. */
    @Transactional
    public DiaryProduct enterProduct(String gtin, Description description, CookpalUser user) {
        // Sent twice at once, both would find nothing yet.
        products.lockBarcode(gtin);
        var product = products.findByGtinAndOwner(gtin, user).orElseGet(() -> startedFrom(findByBarcode(gtin, user)));
        product.setGtin(gtin);
        return save(product, description, user);
    }

    @Transactional
    public DiaryProduct add(Description description, CookpalUser user) {
        return save(new DiaryProduct(), description, user);
    }

    @Transactional
    public DiaryProduct update(Long id, Description description, CookpalUser user) {
        var product = products.findByIdAndOwner(id, user).orElseThrow(ElementNotFound::new);
        if (product.getGtin() != null) {
            products.lockBarcode(product.getGtin());
        }
        return save(product, description, user);
    }

    /**
     * Counts for somebody's household, whoever of them entered the product. The one everybody sees stays as it is until
     * enough households say the same.
     */
    @Transactional
    public DiaryProduct setSizes(Long id, Float packageSize, PortionSize portion, CookpalUser user) {
        var product = findUsable(id, user).orElseThrow(ElementNotFound::new);
        if (product.getGtin() != null) {
            products.lockBarcode(product.getGtin());
        }
        var changed = product.isShared() ? products.findByGtinAndOwner(product.getGtin(), user).orElseGet(() -> ownLike(product, user))
                : product;
        changed.setPackageSize(packageSize);
        changed.setPortion(portion);
        return reviewed(changed, user);
    }

    private static DiaryProduct ownLike(DiaryProduct shared, CookpalUser user) {
        var product = new DiaryProduct();
        product.describeLike(shared);
        product.setGtin(shared.getGtin());
        product.setOwner(user);
        return product;
    }

    @Transactional
    public void delete(Long id, CookpalUser user) {
        products.delete(products.findByIdAndOwner(id, user).orElseThrow(ElementNotFound::new));
    }

    /** With what the product of a barcode is known for, as a description may leave some of it out. */
    private static DiaryProduct startedFrom(Optional<DiaryProduct> known) {
        var product = new DiaryProduct();
        known.ifPresent(product::describeLike);
        return product;
    }

    private DiaryProduct save(DiaryProduct product, Description description, CookpalUser user) {
        product.setOwner(user);
        if (!description.keepsBrand()) {
            product.setBrand(description.brand() == null || description.brand().isBlank() ? null : description.brand().strip());
        }
        product.setName(description.name().strip());
        product.setPackageSize(description.packageSize());
        product.setUnit(description.unit());
        product.setCatalogueFood(description.catalogueFoodId() == null ? null : catalogue.getFood(description.catalogueFoodId()));
        product.setOwnNutrients(description.nutrients());
        return reviewed(product, user);
    }

    private DiaryProduct reviewed(DiaryProduct product, CookpalUser user) {
        var saved = products.saveAndFlush(product);
        if (saved.getGtin() == null) {
            return saved;
        }
        sharing.review(saved.getGtin());
        return findByBarcode(saved.getGtin(), user).orElseThrow();
    }

    private static boolean isUsable(DiaryProduct product, CookpalUser user, Set<Long> fellows) {
        return product.isShared() || isOwn(product, user) || fellows.contains(product.getOwner().getUserId());
    }

    /** Theirs, then their household's latest, then everybody's. */
    private static Comparator<DiaryProduct> nearestTo(CookpalUser user) {
        return Comparator.<DiaryProduct, Boolean>comparing(DiaryProduct::isShared)
                .thenComparing(product -> !product.isShared() && !isOwn(product, user))
                .thenComparing(DiaryProduct::getLastChange, Comparator.reverseOrder());
    }

    private static boolean isOwn(DiaryProduct product, CookpalUser user) {
        return product.getOwner().getUserId().equals(user.getUserId());
    }
}
