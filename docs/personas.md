# Personas

Who CookPal is for. Check a change against each of them before it ships: what does it do for them, and does anybody
see something new they never asked for?

They are made up, but each stands for a way people really use the app. Nobody is one of them all the time.

## The collector

Keeps recipes and nothing else: links from the web, grandma's cards, photos of cookbook pages.

- **Wants:** to save a recipe in seconds, find it again, and read it while cooking.
- **Uses:** recipes, search, collections, notes, cooking mode, the import from other apps.
- **Does not want:** calories, plans or questions about either.
- **Must hold:** without a food diary, nothing of it shows anywhere. The recipes are the first page, and cooking
  starts without a question.

## The planner

Cooks for a family and decides on Sunday what there is all week. Does not care about calories.

- **Wants:** a full week plan with little effort, one shopping list out of it, no meal twice in a row.
- **Uses:** week plan, suggestions, leftovers, shopping list, shared household.
- **Does not want:** numbers next to the meals.
- **Must hold:** the week plan makes sense without the diary, and planning is never about nutrition unless asked for.

## The calorie counter

Keeps a food diary, decides from meal to meal what to eat, and never opens the week plan.

- **Wants:** to add breakfast in two taps, scan packages, and see what is left for today.
- **Uses:** diary, barcode scanner, own products, statistics, cooking without a recipe.
- **Does not want:** to plan ahead, or to write a recipe for a pan of vegetables.
- **Must hold:** everything of the diary can be reached from the diary. Nothing depends on a planned meal.

## The precise cook

Plans, cooks and tracks, and wants the numbers to be right. Often lives with people who do not care.

- **Wants:** to swap an ingredient for the product in the hand, change amounts while cooking, and weigh the result.
- **Uses:** nearly everything: week plan, tracked cooking, products, pots, weighed portions.
- **Does not want:** to enter anything twice, or to do it afterwards from memory.
- **Must hold:** cooking is where a dish gets its calories. Planned meals lead there, and what was entered once is
  known the next time.

## The one who counts roughly

Keeps a diary, but owns no kitchen scale or does not feel like using it.

- **Wants:** a fair estimate with one tap.
- **Uses:** diary, recipes, "a little", "one serving", "a lot".
- **Does not want:** to learn why something should be weighed before being allowed to go on.
- **Must hold:** weighing is always optional, and an estimate is a full answer, not a second choice.

## The one who eats along

Shares a household with somebody who cooks. Keeps a diary, but is rarely at the stove.

- **Wants:** to add what somebody else cooked, with its real ingredients.
- **Uses:** diary, dishes cooked at home, shared week plan and recipes.
- **Does not want:** to go through cooking steps for a meal that is already on the table.
- **Must hold:** a dish can be added without having cooked it. What one person eats stays invisible to the others.

## The shopper

Goes to the shop with a list others in the household fill.

- **Wants:** to tick things off with one hand, in the order of the aisles, without reception.
- **Uses:** shopping list, regular items.
- **Does not want:** to look into recipes to understand the list.
- **Must hold:** the list works offline, and changes of others arrive without anybody losing theirs.

## The host

Runs CookPal on their own server for family and friends.

- **Wants:** an installation that works after one command, quiet updates and backups that can be restored.
- **Uses:** the admin pages, registration modes, invitation links, backups.
- **Does not want:** to need a mail server, an outside service or a fix by hand after an update.
- **Must hold:** defaults are safe and small. Older apps keep working with a newer server and the other way round, as far
  as [api-compatibility.md](api-compatibility.md) promises.

## At a glance

| | Recipes | Cooking mode | Week plan | Shopping list | Diary | Weighing | Household |
|---|---|---|---|---|---|---|---|
| Collector | main | yes | no | rarely | no | no | no |
| Planner | yes | yes | main | main | no | no | yes |
| Calorie counter | some | some | no | no | main | sometimes | no |
| Precise cook | yes | main | yes | yes | main | main | yes |
| Counts roughly | yes | yes | sometimes | sometimes | main | no | sometimes |
| Eats along | some | no | reads it | sometimes | main | sometimes | main |
| Shopper | no | no | no | main | no | no | main |
| Host | yes | yes | sometimes | sometimes | sometimes | no | sometimes |

What cuts across all of them: hands are wet or busy while cooking, texts are skimmed rather than read, many use the
browser on an iPhone instead of an app, and the kitchen or the shop may have no reception.
