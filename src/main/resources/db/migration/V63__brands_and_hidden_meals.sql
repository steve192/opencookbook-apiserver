ALTER TABLE public.diary_food
    -- Null where nobody said, or it is still part of the name.
    ADD COLUMN brand character varying(60);

ALTER TABLE public.cookpal_user
    -- The meals somebody never eats, which their diary leaves out.
    ADD COLUMN hidden_diary_meals character varying(16)[] NOT NULL DEFAULT '{}';
