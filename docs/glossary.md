# Glossary

What the words of CookPal mean, for people who write texts, translate or work on the code. One word per thing, and the
same word on every screen.

Nobody should need this page to use the app. When two things could be mixed up, the screen says it with a name, a state
or a short hint, not with a term that has to be learned: "Curry, not finished yet" says more than "open dish".

## The words

| English | German | French | What it is |
|---|---|---|---|
| Recipe | Rezept | Recette | The instructions. Cooking never changes them |
| Dish | Gericht | Plat | What somebody really cooked, once. It has its own ingredients and its own weight |
| Planned meal | Geplantes Essen | Repas prévu | An entry of the week plan: a recipe, or only a name |
| Meal | Mahlzeit | Repas | Breakfast, lunch, dinner or snacks |
| Ingredient | Zutat | Ingrédient | A line of a recipe or a dish: how much of what |
| Food | Lebensmittel | Aliment | An entry of the food catalogue, such as "butter". Its values are averages |
| Product | Produkt | Produit | Something that was bought or entered by hand, with its brand and the values of its package |
| Portion size | Portionsgröße | Taille des portions | How people usually have a product: by the piece, slice, bar or portion, and what one weighs |
| Serving | Portion | Portion | What one person gets of a recipe or a dish |
| Entry | Eintrag | Entrée | What one person ate, as it stands in the food diary |

## How they belong together

- A recipe can be cooked many times. Each time is a new dish, which starts as a copy of the recipe's ingredients.
- A dish can also start without a recipe. Saved as a recipe, it stays the same dish.
- A planned meal is only a plan. It becomes a dish when somebody cooks it.
- An ingredient is a food until somebody picks the product they really used.
- Everybody who eats from a dish has an entry of their own. Changing the dish changes these entries.

## Easy to mix up

- **Dish and recipe.** Changing an amount while cooking changes the dish. Texts say so where it matters: "The recipe
  stays."
- **Food and product.** Lists keep them apart by their heading: "average values" and "values from the package".
- **Serving and portion.** A serving is a share of a recipe or a dish. A portion size says how much of a product people
  take at once, such as 40 g of muesli. German calls both "Portion", and English texts say "serving" for both.
- **Meal and planned meal.** "Meal" alone is the time of the day. Say what is planned with its name.
- **Dish in a sentence.** Where "dish" sounds stiff, everyday words are fine, such as "How much does the food weigh?".

## Where the code says something else

Classes, functions and variables use the words above. Addresses, JSON fields and tables keep the names they were
released with, since older apps and existing databases depend on them:

| Word | In the code | API | Database |
|---|---|---|---|
| Dish | `CookedDish` | `dishId`, `/diary/dishes` | `cooked_dish`, `cooked_dish_ingredient` |
| The dishes of a recipe | `RecipeDishes` | `/diary/recipes/{recipeId}/cooking` | `cooked_dish` |
| Planned meal | `PlannedMeal` | `recipes` of a week plan day, `plannedMealId` | `weekplan_day_recipe` |
| Food | `CatalogueFood` | `catalogueFoodId`, `plainFoods` | `catalogue_food` |
| Product | `DiaryProduct` | `diaryFoodId`, `/diary/foods` | `diary_food` |
| Portion size | `PortionSize`, `PortionKind` | `portion` | `portion_kind`, `portion_amount` |
| Product of Open Food Facts | `OpenFoodFactsProduct` | `openFoodFactsBarcode`, `openFoodFacts` | `open_food_facts_product` |
| Entry | `DiaryEntry` | `/diary/entries` | `diary_entry` |
