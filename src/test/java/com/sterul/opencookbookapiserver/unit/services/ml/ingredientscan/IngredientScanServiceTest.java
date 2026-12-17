package com.sterul.opencookbookapiserver.unit.services.ml.ingredientscan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.gson.Gson;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.RuleBook;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.ingredientscan.IngredientScanService;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/** What a cook gets for the words the subsystem saw, matched against the shipped catalogue. */
class IngredientScanServiceTest {

    private final IngredientRepository ingredients = mock(IngredientRepository.class);
    private final CatalogueFoodRepository foods = mock(CatalogueFoodRepository.class);
    private final NameRuleService nameRules = mock(NameRuleService.class);
    private final LinkSuggester suggester = new LinkSuggester(ShippedCatalogueMatcher.MATCHER);
    private final CookpalUser cook = new CookpalUser();
    private final List<Ingredient> own = new ArrayList<>();
    private long nextId = 1;

    private final IngredientScanService cut = new IngredientScanService(ingredients, foods, suggester, nameRules);

    @BeforeEach
    void setUp() {
        when(ingredients.findAllByOwnerWithFood(cook)).thenReturn(own);
        when(foods.findByCatalogueKey(anyString())).thenReturn(Optional.empty());
        when(nameRules.ruleBook()).thenReturn(new RuleBook(List.of()));
    }

    @Test
    void anIngredientOfTheSameNameIsRecognisedWithoutTheCatalogue() {
        owns("Eggs", null);

        assertThat(recognised("eggs")).containsExactly("Eggs");
    }

    @Test
    void aGermanIngredientIsRecognisedThroughItsFood() {
        owns("Möhren", foodOf("carrots"));

        assertThat(recognised("carrots")).containsExactly("Möhren");
    }

    @Test
    void anIngredientOfAnotherPreparationOfTheFoodIsRecognised() {
        var boiled = CatalogueFood.builder().id(nextId++).catalogueKey("boiled").variantOf(foodOf("carrots")).build();
        owns("Gekochte Möhren", boiled);

        assertThat(recognised("carrots")).containsExactly("Gekochte Möhren");
    }

    @Test
    void theVeryFoodIsPreferredToAnotherPreparationOfIt() {
        var carrots = foodOf("carrots");
        owns("Gekochte Möhren", CatalogueFood.builder().id(nextId++).catalogueKey("boiled").variantOf(carrots).build());
        owns("Möhren", carrots);

        assertThat(recognised("carrots")).containsExactly("Möhren");
    }

    @Test
    void whatTheCookHasNoIngredientForIsLeftOut() {
        foodOf("broccoli");
        owns("Möhren", foodOf("carrots"));

        assertThat(recognised("broccoli", "a thing nobody can eat", "carrots")).containsExactly("Möhren");
    }

    @Test
    void anIngredientSeenTwiceIsNamedOnce() {
        owns("Carrots", foodOf("carrots"));

        assertThat(recognised("carrots", "Carrots", "carrot")).containsExactly("Carrots");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "[]", "not json"})
    void anUnreadableResultIsAFailedScan(String result) {
        var thrown = assertThrows(MlSubsystemException.class, () -> cut.recognised(result, cook));

        assertEquals(ApiErrorCode.SCAN_FAILED, thrown.getErrorCode());
    }

    private List<String> recognised(String... seen) {
        var result = new Gson().toJson(new Seen(List.of(seen)));
        return cut.recognised(result, cook).stream().map(Ingredient::getName).toList();
    }

    private record Seen(List<String> ingredients) {
    }

    /** The stored food the shipped catalogue finds for an English name. */
    private CatalogueFood foodOf(String name) {
        var key = suggester.suggest(name, "en", nameRules.ruleBook()).map(MatchCandidate::foodKey).orElseThrow();
        var food = CatalogueFood.builder().id(nextId++).catalogueKey(key).build();
        when(foods.findByCatalogueKey(key)).thenReturn(Optional.of(food));
        return food;
    }

    private void owns(String name, CatalogueFood food) {
        var ingredient = new Ingredient();
        ingredient.setId(nextId++);
        ingredient.setName(name);
        ingredient.setCatalogueFood(food);
        own.add(ingredient);
    }
}
