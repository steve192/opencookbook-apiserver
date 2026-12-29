package com.sterul.opencookbookapiserver.services.catalogue;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.repositories.CatalogueNameRuleRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryProductRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;

/** What refers to a catalogue food and follows it when it is merged into another. */
@Component
public class CatalogueFoodReferences {

    private final IngredientRepository ingredientRepository;
    private final CatalogueNameRuleRepository nameRuleRepository;
    private final DiaryProductRepository diaryFoodRepository;
    private final DiaryEntryRepository diaryEntryRepository;

    public CatalogueFoodReferences(IngredientRepository ingredientRepository, CatalogueNameRuleRepository nameRuleRepository,
            DiaryProductRepository diaryFoodRepository, DiaryEntryRepository diaryEntryRepository) {
        this.ingredientRepository = ingredientRepository;
        this.nameRuleRepository = nameRuleRepository;
        this.diaryFoodRepository = diaryFoodRepository;
        this.diaryEntryRepository = diaryEntryRepository;
    }

    /** Whether deleting the food would take something from somebody; a diary entry only loses its picture. */
    public boolean stillNeed(CatalogueFood food) {
        return ingredientRepository.countByCatalogueFood(food) > 0 || diaryFoodRepository.existsByCatalogueFood(food);
    }

    /** @return how many ingredients were relinked */
    public int move(CatalogueFood source, CatalogueFood target) {
        nameRuleRepository.moveToProduct(source, target);
        diaryFoodRepository.moveToCatalogueFood(source, target);
        diaryEntryRepository.moveToCatalogueFood(source, target);
        return ingredientRepository.relink(source, target);
    }
}
