ALTER TABLE public.diary_food
    -- How people usually have it, and what one of that holds in the unit of the product. Null where nobody said.
    ADD COLUMN portion_kind character varying(16),
    ADD COLUMN portion_amount real;

ALTER TABLE public.diary_entry
    -- Three slices, of which amount says what they weigh. Null for something weighed.
    ADD COLUMN piece_count real,
    ADD COLUMN counted_as character varying(16),
    ADD CONSTRAINT diary_entry_counted CHECK ((piece_count IS NULL) = (counted_as IS NULL));

ALTER TABLE public.cooked_dish_ingredient
    ADD COLUMN open_food_facts_portion_kind character varying(16),
    ADD COLUMN open_food_facts_portion_amount real;

ALTER TABLE public.open_food_facts_product
    ADD COLUMN portion_kind character varying(16),
    ADD COLUMN portion_amount real;

-- Downloaded again, with the serving sizes.
TRUNCATE public.open_food_facts_product, public.open_food_facts_release;
