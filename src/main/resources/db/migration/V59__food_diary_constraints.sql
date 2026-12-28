-- The first pot is special, so its place is stored instead of following from the ids.
ALTER TABLE public.cooked_dish_part ADD COLUMN position integer;
UPDATE public.cooked_dish_part part SET position = placed.position
FROM (SELECT id, row_number() OVER (PARTITION BY cooked_dish_id ORDER BY id) - 1 AS position
      FROM public.cooked_dish_part) placed
WHERE placed.id = part.id;
ALTER TABLE public.cooked_dish_part
    ALTER COLUMN position SET NOT NULL,
    -- Deferred, as new pots are stored before the ones they replace are deleted.
    ADD CONSTRAINT cooked_dish_part_one_per_position UNIQUE (cooked_dish_id, position) DEFERRABLE INITIALLY DEFERRED;
-- The constraint's index does its work.
DROP INDEX public.cooked_dish_part_by_dish;

-- The unique ones each cover only half of the dishes, so deleting a recipe could not use them.
CREATE INDEX cooked_dish_by_recipe ON public.cooked_dish (recipe_id);
CREATE INDEX cooked_dish_by_owner ON public.cooked_dish (owner_user_id);
CREATE INDEX cooked_dish_by_household ON public.cooked_dish (household_id);

ALTER TABLE public.diary_entry
    ADD CONSTRAINT diary_entry_amount_with_unit CHECK ((amount IS NULL) = (unit IS NULL));
