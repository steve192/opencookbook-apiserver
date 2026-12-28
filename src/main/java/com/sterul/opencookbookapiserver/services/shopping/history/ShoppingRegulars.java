package com.sterul.opencookbookapiserver.services.shopping.history;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.shopping.Rhythm;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingList;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingRegular;
import com.sterul.opencookbookapiserver.repositories.ShoppingRegularRepository;
import com.sterul.opencookbookapiserver.repositories.projections.NamedProduct;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.shopping.ShoppingListService;
import com.sterul.opencookbookapiserver.services.shopping.ShoppingNames;

/** The products each list buys at a rhythm, learned from its purchases. */
@Service
@Transactional
public class ShoppingRegulars {

    private final ShoppingRegularRepository repository;
    private final ShoppingHistory history;
    private final ShoppingListService lists;
    private final Clock clock;

    /** @param onListUnderAnotherName so there is no need to suggest it */
    public record KnownRegular(ShoppingRegular regular, boolean onListUnderAnotherName) {

        public List<Rhythm.Window> windows() {
            return onListUnderAnotherName ? List.of() : regular.windows();
        }
    }

    public ShoppingRegulars(ShoppingRegularRepository repository, ShoppingHistory history, ShoppingListService lists,
            Clock clock) {
        this.repository = repository;
        this.history = history;
        this.lists = lists;
        this.clock = clock;
    }

    /** From the product's purchases, whenever they may have changed. */
    void learn(ShoppingList list, String productKey) {
        var purchases = history.purchases(list, productKey);
        var known = repository.findByListAndProductKey(list, productKey);
        if (purchases.isEmpty() && !known.map(ShoppingRegular::isMuted).orElse(false)) {
            known.ifPresent(repository::delete);
            return;
        }
        var regular = known.orElseGet(() -> ShoppingRegular.builder().list(list).productKey(productKey).build());
        regular.learn(purchases);
        repository.save(regular);
    }

    /** Muted ones stay without purchases, so their names may no longer be in the history. */
    List<NamedProduct> mutedProducts() {
        return repository.findAllByMutedTrue().stream()
                .map(regular -> new NamedProduct(regular.getList().getId(), ShoppingNames.key(regular.getName()),
                        regular.getProductKey()))
                .toList();
    }

    /** Once the history counts these names as other products, which start with what was chosen for the former ones. */
    void recount(ShoppingList list, List<RecountedName> names) {
        var former = repository.findAllByList(list).stream()
                .collect(Collectors.toMap(ShoppingRegular::getProductKey, Function.identity()));
        // Told before any is changed, as a product may lose one name and gain another in the same night.
        var muted = former.values().stream().filter(ShoppingRegular::isMuted).map(ShoppingRegular::getProductKey)
                .collect(Collectors.toSet());
        var known = new HashMap<>(former);
        names.stream().filter(name -> former.containsKey(name.before())).forEach(name -> {
            var regular = known.computeIfAbsent(name.now(),
                    product -> repository.save(former.get(name.before()).asProduct(product)));
            if (muted.contains(name.before())) {
                regular.mute(true);
            }
        });

        var now = names.stream().map(RecountedName::now).collect(Collectors.toSet());
        var before = names.stream().map(RecountedName::before).filter(product -> !now.contains(product))
                .collect(Collectors.toSet());
        // Unlike a product no longer bought, one without names is not kept for being muted.
        before.stream().filter(product -> former.containsKey(product) && history.purchases(list, product).isEmpty())
                .forEach(product -> repository.delete(former.get(product)));
        Stream.concat(before.stream(), now.stream()).forEach(product -> learn(list, product));
    }

    @Transactional(readOnly = true)
    public List<KnownRegular> regularsOf(Long listId, PlanScope scope) {
        var list = lists.listIn(listId, scope);
        var onList = history.productsOn(list);
        return repository.findShownIn(list).stream().map(regular -> known(regular, onList)).toList();
    }

    private static KnownRegular known(ShoppingRegular regular, List<NamedProduct> onList) {
        return new KnownRegular(regular, onList.stream().anyMatch(isOtherNameOf(regular)));
    }

    /** Its own name is left to the devices, which know at once when it goes on or off the list. */
    private static Predicate<NamedProduct> isOtherNameOf(ShoppingRegular regular) {
        var nameKey = ShoppingNames.key(regular.getName());
        return listed -> listed.productKey().equals(regular.getProductKey()) && !listed.nameKey().equals(nameKey);
    }

    public KnownRegular mute(Long listId, PlanScope scope, Long regularId, boolean muted) {
        return change(listId, scope, regularId, regular -> regular.mute(muted));
    }

    public KnownRegular notNow(Long listId, PlanScope scope, Long regularId) {
        return change(listId, scope, regularId, regular -> regular.notNow(clock.instant()));
    }

    /** Under the list's lock, like the purchases it learns from. */
    private KnownRegular change(Long listId, PlanScope scope, Long regularId, Consumer<ShoppingRegular> change) {
        var list = lists.lockedIn(listId, scope);
        var regular = repository.findByIdAndList(regularId, list).orElseThrow(ElementNotFound::new);
        change.accept(regular);
        return known(repository.save(regular), history.productsOn(list));
    }

    /** What the list stopped buying a year ago; a muted one stays, so it is never suggested again. */
    public void forgetOld() {
        repository.deleteUnmutedBoughtBefore(clock.instant().minus(ShoppingHistory.KEPT));
    }
}
