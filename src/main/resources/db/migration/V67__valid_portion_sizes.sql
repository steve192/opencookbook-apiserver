UPDATE public.diary_food
SET portion_kind = NULL, portion_amount = NULL
WHERE portion_kind = 'PACKAGE' AND package_size IS NULL;

ALTER TABLE public.diary_food
    -- A whole package needs a known size, and only what is counted says what one of it holds.
    ADD CONSTRAINT diary_food_portion CHECK (CASE
        WHEN portion_kind IS NULL THEN portion_amount IS NULL
        WHEN portion_kind = 'PACKAGE' THEN package_size IS NOT NULL AND portion_amount IS NULL
        WHEN portion_kind = 'WEIGHED' THEN portion_amount IS NULL
        ELSE portion_amount IS NOT NULL
    END);
