-- A limit in grams became the style it stood for.
UPDATE public.recipe_collection
    SET rule = (rule - 'maxCarbohydrates')
        || CASE WHEN rule ->> 'maxCarbohydrates' IS NULL THEN '{}'::jsonb ELSE '{"macroStyle": "LOW_CARB"}'::jsonb END
    WHERE rule IS NOT NULL;
