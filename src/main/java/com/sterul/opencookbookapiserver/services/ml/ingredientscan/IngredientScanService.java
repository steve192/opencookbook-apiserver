package com.sterul.opencookbookapiserver.services.ml.ingredientscan;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;

/** Finds the cook's own ingredients among the foods the subsystem saw in a photograph. */
@Service
@ConditionalOnMlConfigured
public class IngredientScanService {

    private static final String SEEN_LANGUAGE = "en";

    private final Gson gson = new Gson();
    private final IngredientRepository ingredientRepository;
    private final CatalogueFoodRepository foodRepository;
    private final LinkSuggester suggester;
    private final NameRuleService nameRules;

    public IngredientScanService(IngredientRepository ingredientRepository, CatalogueFoodRepository foodRepository,
            LinkSuggester suggester, NameRuleService nameRules) {
        this.ingredientRepository = ingredientRepository;
        this.foodRepository = foodRepository;
        this.suggester = suggester;
        this.nameRules = nameRules;
    }

    /**
     * Foods the cook has no ingredient for are left out: no recipe of theirs could use them.
     *
     * @param resultJson what the subsystem returned
     * @throws MlSubsystemException when it cannot be read
     */
    @Transactional(readOnly = true)
    public List<Ingredient> recognised(String resultJson, CookpalUser owner) {
        var seen = read(resultJson).ingredients();
        var own = ingredientRepository.findAllByOwnerWithFood(owner);
        var rules = nameRules.ruleBook();

        var recognised = new LinkedHashMap<Long, Ingredient>();
        for (var name : seen) {
            named(name, own)
                    .or(() -> suggester.suggest(name, SEEN_LANGUAGE, rules)
                            .flatMap(candidate -> foodRepository.findByCatalogueKey(candidate.foodKey()))
                            .flatMap(food -> madeOf(food, own)))
                    .ifPresent(ingredient -> recognised.putIfAbsent(ingredient.getId(), ingredient));
        }
        return List.copyOf(recognised.values());
    }

    private IngredientScanResult read(String resultJson) {
        try {
            var result = gson.fromJson(resultJson, IngredientScanResult.class);
            if (result != null && result.ingredients() != null) {
                return result;
            }
        } catch (JsonSyntaxException e) {
            throw unreadable(e);
        }
        throw unreadable(null);
    }

    private static MlSubsystemException unreadable(JsonSyntaxException cause) {
        return new MlSubsystemException(ApiErrorCode.SCAN_FAILED,
                "The subsystem's ingredients could not be read", cause);
    }

    private static Optional<Ingredient> named(String name, List<Ingredient> own) {
        var normalised = IngredientNames.normalise(name);
        return own.stream()
                .filter(ingredient -> IngredientNames.normalise(ingredient.getName()).equals(normalised))
                .findFirst();
    }

    /** The ingredient linked to this very food, or else to another preparation of it. */
    private static Optional<Ingredient> madeOf(CatalogueFood food, List<Ingredient> own) {
        var linked = own.stream().filter(ingredient -> ingredient.getCatalogueFood() != null).toList();
        return linked.stream().filter(ingredient -> ingredient.getCatalogueFood().equals(food)).findFirst()
                .or(() -> linked.stream()
                        .filter(ingredient -> ingredient.getCatalogueFood().base().equals(food.base()))
                        .findFirst());
    }
}
