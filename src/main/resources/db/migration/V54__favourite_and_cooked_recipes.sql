CREATE TABLE public.favourite_recipe
(
    user_id bigint NOT NULL,
    recipe_id bigint NOT NULL,
    CONSTRAINT favourite_recipe_pkey PRIMARY KEY (user_id, recipe_id),
    CONSTRAINT favourite_recipe_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT favourite_recipe_recipe_fkey FOREIGN KEY (recipe_id)
        REFERENCES public.recipe (id) ON DELETE CASCADE
);
CREATE INDEX favourite_recipe_by_recipe ON public.favourite_recipe (recipe_id);

-- The days somebody cooked a recipe.
CREATE TABLE public.cooked_recipe
(
    user_id bigint NOT NULL,
    recipe_id bigint NOT NULL,
    cooked_on date NOT NULL,
    CONSTRAINT cooked_recipe_pkey PRIMARY KEY (user_id, recipe_id, cooked_on),
    CONSTRAINT cooked_recipe_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE,
    CONSTRAINT cooked_recipe_recipe_fkey FOREIGN KEY (recipe_id)
        REFERENCES public.recipe (id) ON DELETE CASCADE
);
CREATE INDEX cooked_recipe_by_recipe ON public.cooked_recipe (recipe_id);

-- Whether what a member cooked counts for the others of the household, and the other way round.
ALTER TABLE public.household_membership ADD COLUMN share_cooking boolean NOT NULL DEFAULT true;
