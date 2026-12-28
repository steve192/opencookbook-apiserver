ALTER TABLE public.cookpal_user
    -- Whether somebody keeps a food diary. Null: not asked yet.
    ADD COLUMN food_diary boolean,
    ADD COLUMN food_diary_consent_at timestamp(6) with time zone,
    ADD COLUMN start_page character varying(16) NOT NULL DEFAULT 'RECIPES';

-- After how many households entered the same product everybody sees it.
ALTER TABLE public.instance_settings ADD COLUMN product_confirmations integer NOT NULL DEFAULT 3;

-- What somebody wants to eat in a day, from a day on. A new row per change, so past days keep their target.
CREATE TABLE public.diary_target
(
    id bigint NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    user_id bigint NOT NULL,
    valid_from date NOT NULL,
    -- Null: just keeps track.
    energy_kcal integer,
    protein integer,
    carbohydrates integer,
    fat integer,
    CONSTRAINT diary_target_pkey PRIMARY KEY (id),
    CONSTRAINT diary_target_one_per_day UNIQUE (user_id, valid_from),
    CONSTRAINT diary_target_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE
);
CREATE SEQUENCE public.diary_target_seq START WITH 1 INCREMENT BY 1;

-- What somebody added to the diary beyond the catalogue: a scanned product or a food of their own.
CREATE TABLE public.diary_food
(
    id bigint NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    -- EAN-8 or EAN-13; an UPC-A gets a leading zero. Null for a food without a barcode.
    gtin character varying(13),
    -- Null: shared with everybody.
    owner_user_id bigint,
    name character varying(120) NOT NULL,
    -- In the unit its values are for 100 of.
    package_size real,
    unit character varying(16) NOT NULL,
    catalogue_food_id bigint,
    energy_kcal real,
    energy_kj real,
    fat real,
    saturated_fat real,
    carbohydrates real,
    sugar real,
    fibre real,
    protein real,
    salt real,
    CONSTRAINT diary_food_pkey PRIMARY KEY (id),
    CONSTRAINT diary_food_linked_or_own_values CHECK ((catalogue_food_id IS NULL) = (energy_kcal IS NOT NULL)),
    CONSTRAINT diary_food_shared_has_barcode CHECK (owner_user_id IS NOT NULL OR gtin IS NOT NULL),
    CONSTRAINT diary_food_owner_fkey FOREIGN KEY (owner_user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT diary_food_catalogue_food_fkey FOREIGN KEY (catalogue_food_id)
        REFERENCES public.catalogue_food (id)
);
CREATE SEQUENCE public.diary_food_seq START WITH 1 INCREMENT BY 1;
CREATE UNIQUE INDEX diary_food_one_per_owner ON public.diary_food (gtin, owner_user_id);
CREATE UNIQUE INDEX diary_food_one_shared ON public.diary_food (gtin) WHERE owner_user_id IS NULL;
CREATE INDEX diary_food_by_owner ON public.diary_food (owner_user_id);
CREATE INDEX diary_food_by_catalogue_food ON public.diary_food (catalogue_food_id);

-- What somebody ate. Keeps its own values, so changing a recipe or product later leaves the past alone.
CREATE TABLE public.diary_entry
(
    id character varying(36) NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    user_id bigint NOT NULL,
    eaten_on date NOT NULL,
    meal character varying(16) NOT NULL,
    name character varying(255) NOT NULL,
    -- Both null where only the calories are known.
    amount real,
    unit character varying(16),
    energy_kcal real NOT NULL,
    energy_kj real,
    fat real,
    saturated_fat real,
    carbohydrates real,
    sugar real,
    fibre real,
    protein real,
    salt real,
    -- Where it came from, as long as that exists.
    recipe_id bigint,
    catalogue_food_id bigint,
    diary_food_id bigint,
    planned_meal_id character varying(255),
    CONSTRAINT diary_entry_pkey PRIMARY KEY (id),
    CONSTRAINT diary_entry_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT diary_entry_recipe_fkey FOREIGN KEY (recipe_id)
        REFERENCES public.recipe (id) ON DELETE SET NULL,
    CONSTRAINT diary_entry_catalogue_food_fkey FOREIGN KEY (catalogue_food_id)
        REFERENCES public.catalogue_food (id) ON DELETE SET NULL,
    CONSTRAINT diary_entry_diary_food_fkey FOREIGN KEY (diary_food_id)
        REFERENCES public.diary_food (id) ON DELETE SET NULL
);
CREATE INDEX diary_entry_by_user_and_day ON public.diary_entry (user_id, eaten_on);
CREATE INDEX diary_entry_by_recipe ON public.diary_entry (recipe_id);
CREATE INDEX diary_entry_by_catalogue_food ON public.diary_entry (catalogue_food_id);
CREATE INDEX diary_entry_by_diary_food ON public.diary_entry (diary_food_id);

-- A recipe as it was cooked on a day, for weighing portions of it.
CREATE TABLE public.cooked_dish
(
    id bigint NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    owner_user_id bigint,
    household_id character varying(36),
    recipe_id bigint NOT NULL,
    cooked_on date NOT NULL,
    servings integer NOT NULL,
    CONSTRAINT cooked_dish_pkey PRIMARY KEY (id),
    CONSTRAINT cooked_dish_one_scope CHECK ((owner_user_id IS NULL) <> (household_id IS NULL)),
    CONSTRAINT cooked_dish_owner_fkey FOREIGN KEY (owner_user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT cooked_dish_household_fkey FOREIGN KEY (household_id)
        REFERENCES public.household (id) ON DELETE CASCADE,
    CONSTRAINT cooked_dish_recipe_fkey FOREIGN KEY (recipe_id)
        REFERENCES public.recipe (id) ON DELETE CASCADE
);
CREATE SEQUENCE public.cooked_dish_seq START WITH 1 INCREMENT BY 1;
CREATE UNIQUE INDEX cooked_dish_one_per_person ON public.cooked_dish (recipe_id, cooked_on, owner_user_id)
    WHERE household_id IS NULL;
CREATE UNIQUE INDEX cooked_dish_one_per_household ON public.cooked_dish (recipe_id, cooked_on, household_id)
    WHERE owner_user_id IS NULL;

-- One pot of a dish. The first holds whatever has no pot of its own, so it lists no ingredients.
CREATE TABLE public.cooked_dish_part
(
    id bigint NOT NULL,
    cooked_dish_id bigint NOT NULL,
    -- Of the finished food without the pot. Null: not weighed.
    grams real,
    CONSTRAINT cooked_dish_part_pkey PRIMARY KEY (id),
    CONSTRAINT cooked_dish_part_dish_fkey FOREIGN KEY (cooked_dish_id)
        REFERENCES public.cooked_dish (id) ON DELETE CASCADE
);
CREATE SEQUENCE public.cooked_dish_part_seq START WITH 1 INCREMENT BY 1;
CREATE INDEX cooked_dish_part_by_dish ON public.cooked_dish_part (cooked_dish_id);

CREATE TABLE public.cooked_dish_part_ingredient
(
    part_id bigint NOT NULL,
    ingredient_id bigint NOT NULL,
    CONSTRAINT cooked_dish_part_ingredient_pkey PRIMARY KEY (part_id, ingredient_id),
    CONSTRAINT cooked_dish_part_ingredient_part_fkey FOREIGN KEY (part_id)
        REFERENCES public.cooked_dish_part (id) ON DELETE CASCADE,
    CONSTRAINT cooked_dish_part_ingredient_ingredient_fkey FOREIGN KEY (ingredient_id)
        REFERENCES public.ingredient (id) ON DELETE CASCADE
);
CREATE INDEX cooked_dish_part_ingredient_by_ingredient ON public.cooked_dish_part_ingredient (ingredient_id);

-- What somebody at the scale put on another member's plate, until that member adds it or two days have passed.
CREATE TABLE public.served_plate
(
    id bigint NOT NULL,
    created_on timestamp(6) with time zone,
    last_change timestamp(6) with time zone,
    part_id bigint NOT NULL,
    member_user_id bigint NOT NULL,
    served_by_user_id bigint NOT NULL,
    grams real NOT NULL,
    served_on date NOT NULL,
    CONSTRAINT served_plate_pkey PRIMARY KEY (id),
    CONSTRAINT served_plate_one_per_member UNIQUE (part_id, member_user_id, served_on),
    CONSTRAINT served_plate_part_fkey FOREIGN KEY (part_id)
        REFERENCES public.cooked_dish_part (id) ON DELETE CASCADE,
    CONSTRAINT served_plate_member_fkey FOREIGN KEY (member_user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT served_plate_served_by_fkey FOREIGN KEY (served_by_user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE
);
CREATE SEQUENCE public.served_plate_seq START WITH 1 INCREMENT BY 1;
CREATE INDEX served_plate_by_member ON public.served_plate (member_user_id);
CREATE INDEX served_plate_by_server ON public.served_plate (served_by_user_id);
