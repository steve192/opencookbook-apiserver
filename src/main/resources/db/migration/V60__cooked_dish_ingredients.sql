-- The pots somebody has at home, so nobody weighs an empty one twice.
CREATE TABLE public.kitchen_pot
(
    id bigint NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    owner_user_id bigint,
    household_id character varying(36),
    name character varying(60) NOT NULL,
    -- Empty.
    grams real NOT NULL,
    CONSTRAINT kitchen_pot_pkey PRIMARY KEY (id),
    CONSTRAINT kitchen_pot_one_scope CHECK ((owner_user_id IS NULL) <> (household_id IS NULL)),
    CONSTRAINT kitchen_pot_owner_fkey FOREIGN KEY (owner_user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT kitchen_pot_household_fkey FOREIGN KEY (household_id)
        REFERENCES public.household (id) ON DELETE CASCADE
);
CREATE SEQUENCE public.kitchen_pot_seq START WITH 1 INCREMENT BY 1;
CREATE INDEX kitchen_pot_by_owner ON public.kitchen_pot (owner_user_id);
CREATE INDEX kitchen_pot_by_household ON public.kitchen_pot (household_id);

ALTER TABLE public.cooked_dish
    -- Null for a dish cooked without a recipe.
    ALTER COLUMN recipe_id DROP NOT NULL,
    -- Only without a recipe; empty where nobody gave it a name.
    ADD COLUMN title character varying(255),
    ADD COLUMN state character varying(16) NOT NULL DEFAULT 'FINISHED',
    -- When somebody first ate from a dish that was tracked while cooking.
    ADD COLUMN finished_on date,
    ADD COLUMN remembered boolean NOT NULL DEFAULT false,
    ADD COLUMN planned_meal_id character varying(255),
    ADD COLUMN pot_id bigint,
    ADD CONSTRAINT cooked_dish_recipe_or_title CHECK ((recipe_id IS NULL) = (title IS NOT NULL)),
    ADD CONSTRAINT cooked_dish_pot_fkey FOREIGN KEY (pot_id)
        REFERENCES public.kitchen_pot (id) ON DELETE SET NULL;
ALTER TABLE public.cooked_dish ALTER COLUMN state DROP DEFAULT, ALTER COLUMN remembered DROP DEFAULT;
CREATE INDEX cooked_dish_by_pot ON public.cooked_dish (pot_id);

-- What went into a dish. One without any was cooked as its recipe says.
CREATE TABLE public.cooked_dish_ingredient
(
    id character varying(36) NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    cooked_dish_id bigint NOT NULL,
    position integer NOT NULL,
    ingredient_id bigint NOT NULL,
    amount real,
    unit character varying(255),
    note character varying(500) NOT NULL,
    -- What the note was written for: "about 1 kg" beside two pieces is of two.
    note_amount real,
    -- The product that was used. Null: the ingredient's average values count.
    diary_food_id bigint,
    -- The recipe's ingredient it stands for. Null for an added one.
    recipe_ingredient_id bigint,
    -- The step an ingredient was added in, from 0.
    step integer,
    left_out boolean NOT NULL,
    CONSTRAINT cooked_dish_ingredient_pkey PRIMARY KEY (id),
    CONSTRAINT cooked_dish_ingredient_dish_fkey FOREIGN KEY (cooked_dish_id)
        REFERENCES public.cooked_dish (id) ON DELETE CASCADE,
    CONSTRAINT cooked_dish_ingredient_ingredient_fkey FOREIGN KEY (ingredient_id)
        REFERENCES public.ingredient (id) ON DELETE CASCADE,
    CONSTRAINT cooked_dish_ingredient_diary_food_fkey FOREIGN KEY (diary_food_id)
        REFERENCES public.diary_food (id) ON DELETE SET NULL,
    CONSTRAINT cooked_dish_ingredient_recipe_ingredient_fkey FOREIGN KEY (recipe_ingredient_id)
        REFERENCES public.ingredient (id) ON DELETE SET NULL
);
CREATE INDEX cooked_dish_ingredient_by_dish ON public.cooked_dish_ingredient (cooked_dish_id);
CREATE INDEX cooked_dish_ingredient_by_ingredient ON public.cooked_dish_ingredient (ingredient_id);
CREATE INDEX cooked_dish_ingredient_by_diary_food ON public.cooked_dish_ingredient (diary_food_id);
CREATE INDEX cooked_dish_ingredient_by_recipe_ingredient ON public.cooked_dish_ingredient (recipe_ingredient_id);

ALTER TABLE public.diary_entry
    ADD COLUMN dish_id bigint,
    ADD CONSTRAINT diary_entry_dish_fkey FOREIGN KEY (dish_id)
        REFERENCES public.cooked_dish (id) ON DELETE SET NULL;
CREATE INDEX diary_entry_by_dish ON public.diary_entry (dish_id);
