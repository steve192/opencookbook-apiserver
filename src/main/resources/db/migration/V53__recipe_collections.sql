-- Groups become collections: one person's, holding any recipe that person can read.
ALTER TABLE public.recipe_group RENAME TO recipe_collection;
ALTER SEQUENCE public.recipe_group_seq RENAME TO recipe_collection_seq;
ALTER TABLE public.recipe_collection RENAME CONSTRAINT recipe_group_pkey TO recipe_collection_pkey;
ALTER TABLE public.recipe_collection
    ADD COLUMN on_start_page boolean NOT NULL DEFAULT true,
    -- What fills it by itself; null for one filled by hand.
    ADD COLUMN rule jsonb;
CREATE INDEX recipe_collection_by_owner ON public.recipe_collection (owner_user_id);

CREATE TABLE public.recipe_collection_recipe
(
    collection_id bigint NOT NULL,
    recipe_id bigint NOT NULL,
    CONSTRAINT recipe_collection_recipe_pkey PRIMARY KEY (collection_id, recipe_id),
    CONSTRAINT recipe_collection_recipe_collection_fkey FOREIGN KEY (collection_id)
        REFERENCES public.recipe_collection (id) ON DELETE CASCADE,
    CONSTRAINT recipe_collection_recipe_recipe_fkey FOREIGN KEY (recipe_id)
        REFERENCES public.recipe (id) ON DELETE CASCADE
);
CREATE INDEX recipe_collection_recipe_by_recipe ON public.recipe_collection_recipe (recipe_id);
INSERT INTO public.recipe_collection_recipe (collection_id, recipe_id)
    SELECT DISTINCT recipe_groups_id, recipe_id FROM public.recipe_recipe_groups;
DROP TABLE public.recipe_recipe_groups;

-- Hidden rather than shown, so a household joined later shows it too.
CREATE TABLE public.recipe_collection_hidden_in
(
    collection_id bigint NOT NULL,
    household_id character varying(36) NOT NULL,
    CONSTRAINT recipe_collection_hidden_in_pkey PRIMARY KEY (collection_id, household_id),
    CONSTRAINT recipe_collection_hidden_in_collection_fkey FOREIGN KEY (collection_id)
        REFERENCES public.recipe_collection (id) ON DELETE CASCADE,
    CONSTRAINT recipe_collection_hidden_in_household_fkey FOREIGN KEY (household_id)
        REFERENCES public.household (id) ON DELETE CASCADE
);

UPDATE public.audit_log SET action = replace(action, 'RECIPE_GROUP_', 'RECIPE_COLLECTION_')
    WHERE action LIKE 'RECIPE\_GROUP\_%';
UPDATE public.audit_log SET target_type = 'RECIPE_COLLECTION' WHERE target_type = 'RECIPE_GROUP';
