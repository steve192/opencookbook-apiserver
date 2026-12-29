-- Cooking a recipe again is a new dish, also on the same day.
DROP INDEX public.cooked_dish_one_per_person;
DROP INDEX public.cooked_dish_one_per_household;

ALTER TABLE public.diary_target
    -- What each meal gets of the day. Null in all four: the day isn't divided.
    ADD COLUMN breakfast_percent integer,
    ADD COLUMN lunch_percent integer,
    ADD COLUMN dinner_percent integer,
    ADD COLUMN snack_percent integer,
    -- How much more Saturday and Sunday get than the other days, which get less so the week stays the same.
    ADD COLUMN weekend_extra_percent integer NOT NULL DEFAULT 0,
    ADD CONSTRAINT diary_target_whole_day_divided CHECK (
        num_nulls(breakfast_percent, lunch_percent, dinner_percent, snack_percent) = 4
        OR num_nulls(breakfast_percent, lunch_percent, dinner_percent, snack_percent) = 0
            AND breakfast_percent + lunch_percent + dinner_percent + snack_percent = 100);
ALTER TABLE public.diary_target ALTER COLUMN weekend_extra_percent DROP DEFAULT;
