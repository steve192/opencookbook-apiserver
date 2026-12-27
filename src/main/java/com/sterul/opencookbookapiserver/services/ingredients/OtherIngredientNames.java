package com.sterul.opencookbookapiserver.services.ingredients;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFoodName;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;
import com.sterul.opencookbookapiserver.services.languages.UserLanguages;

/** What else the ingredients in a cookbook are called, so that a search for carrots finds the ones written otherwise. */
@Service
public class OtherIngredientNames {
    private final IngredientRepository ingredients;
    private final CookbookAccess cookbookAccess;
    private final UserLanguages languages;

    public OtherIngredientNames(IngredientRepository ingredients, CookbookAccess cookbookAccess,
            UserLanguages languages) {
        this.ingredients = ingredients;
        this.cookbookAccess = cookbookAccess;
        this.languages = languages;
    }

    /** @param names all names of the food, those the ingredients have included */
    public record NamedFood(List<Long> ingredientIds, List<String> names) {
    }

    @Transactional(readOnly = true)
    public List<NamedFood> readableBy(CookpalUser reader) {
        var language = languages.forUser(reader).getLanguage();
        return ingredients.findLinkedOfOwners(cookbookAccess.visibleOwnerIds(reader)).stream()
                .collect(Collectors.groupingBy(ingredient -> ingredient.getCatalogueFood().base(),
                        Collectors.mapping(Ingredient::getId, Collectors.toList())))
                .entrySet().stream()
                .map(food -> new NamedFood(food.getValue(), namesOf(food.getKey(), language)))
                .filter(food -> !food.names().isEmpty())
                .toList();
    }

    private static List<String> namesOf(CatalogueFood food, String language) {
        return food.getNames().stream().filter(name -> name.getLanguageIsoCode().equals(language))
                .map(CatalogueFoodName::getName).toList();
    }
}
