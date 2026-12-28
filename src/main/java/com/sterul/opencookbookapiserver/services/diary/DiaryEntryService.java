package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.LongFunction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryTargetRepository;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

/** What somebody ate. Nobody but them reads it: not their household, not an administrator. */
@Service
@Transactional
public class DiaryEntryService {

    /** Long enough to know somebody's habits, short enough to forget last season's. */
    private static final Period HABITS = Period.ofWeeks(8);
    private static final int OFTEN_LIMIT = 30;

    private final DiaryEntryRepository entries;
    private final DiaryTargetRepository targets;
    private final DiaryFoodService foods;
    private final CatalogueFoodRepository catalogue;
    private final RecipeService recipes;
    private final ServedPlateRepository plates;

    public DiaryEntryService(DiaryEntryRepository entries, DiaryTargetRepository targets, DiaryFoodService foods,
            CatalogueFoodRepository catalogue, RecipeService recipes, ServedPlateRepository plates) {
        this.entries = entries;
        this.targets = targets;
        this.foods = foods;
        this.catalogue = catalogue;
        this.recipes = recipes;
        this.plates = plates;
    }

    /** What the app knows about an entry; the ids name where it came from. */
    public record Eaten(LocalDate day, DiaryMeal meal, String name, Float amount, DiaryUnit unit,
            NutrientValues nutrients, Long recipeId, Long catalogueFoodId, Long diaryFoodId, String plannedMealId) {
    }

    /** @param times how often in the last weeks */
    public record Habit(DiaryEntry last, long times) {
    }

    @Transactional(readOnly = true)
    public List<DiaryEntry> between(LocalDate from, LocalDate to, CookpalUser user) {
        return entries.findBetween(user.getUserId(), from, to);
    }

    @Transactional(readOnly = true)
    public List<DiaryEntry> all(CookpalUser user) {
        return entries.findAllByUserIdOrderByEatenOnAscCreatedOnAsc(user.getUserId());
    }

    /**
     * An entry may arrive days after it was made offline, so what it came from can be gone by then. It is kept all
     * the same, as it was eaten.
     */
    public DiaryEntry save(String id, Eaten eaten, CookpalUser user) {
        var known = entries.findById(id);
        var entry = known.orElseGet(() -> newEntry(id, user));
        requireOwn(entry, user);
        entry.setEatenOn(eaten.day());
        entry.setMeal(eaten.meal());
        entry.setName(eaten.name().strip());
        entry.setAmount(eaten.amount());
        entry.setUnit(eaten.unit());
        entry.setNutrients(eaten.nutrients());
        entry.setRecipe(find(eaten.recipeId(), recipeId -> recipes.findRecipeFor(recipeId, user)));
        entry.setCatalogueFood(find(eaten.catalogueFoodId(), catalogue::findById));
        entry.setDiaryFood(find(eaten.diaryFoodId(), foodId -> foods.findUsable(foodId, user)));
        entry.setPlannedMealId(eaten.plannedMealId());
        if (known.isEmpty() && entry.getRecipe() != null) {
            plates.deleteServedTo(user, eaten.day(), entry.getRecipe());
        }
        return entries.save(entry);
    }

    public void delete(String id, CookpalUser user) {
        entries.findById(id).ifPresent(entry -> {
            requireOwn(entry, user);
            entries.delete(entry);
        });
    }

    /** What somebody often has, the most frequent first, as they had it last. */
    @Transactional(readOnly = true)
    public List<Habit> often(LocalDate today, CookpalUser user) {
        return DiarySource.group(entries.findBetween(user.getUserId(), today.minus(HABITS), today)).stream()
                .map(same -> new Habit(same.getLast(), same.size()))
                .sorted(Comparator.comparingLong(Habit::times).reversed())
                .limit(OFTEN_LIMIT)
                .toList();
    }

    /** Entries and targets; products somebody entered stay, as their household may use them. */
    public void deleteDiary(CookpalUser user) {
        entries.deleteAllOf(user.getUserId());
        targets.deleteAllByUserId(user.getUserId());
    }

    private static DiaryEntry newEntry(String id, CookpalUser user) {
        var entry = new DiaryEntry();
        entry.setId(id);
        entry.setUserId(user.getUserId());
        return entry;
    }

    private static void requireOwn(DiaryEntry entry, CookpalUser user) {
        if (!entry.getUserId().equals(user.getUserId())) {
            throw new ElementNotFound();
        }
    }

    private static <T> T find(Long id, LongFunction<Optional<T>> finder) {
        return id == null ? null : finder.apply(id).orElse(null);
    }
}
