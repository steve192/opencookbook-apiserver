-- Foods that are the same whoever sells them, where the food diary need not offer to scan a package.
CREATE TABLE public.unbranded_food
(
    catalogue_food_id bigint NOT NULL,
    CONSTRAINT unbranded_food_pkey PRIMARY KEY (catalogue_food_id),
    CONSTRAINT unbranded_food_food_fkey FOREIGN KEY (catalogue_food_id)
        REFERENCES public.catalogue_food (id) ON DELETE CASCADE
);
