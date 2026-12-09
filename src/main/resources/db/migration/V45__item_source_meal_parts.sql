-- The weekplan meal an item was imported for, and that meal's part of the item's spec, so removing the meal from
-- the plan can take back what it asked for. Items imported before have neither and are never offered.
ALTER TABLE public.shopping_item_source
    ADD COLUMN meal_id character varying(36),
    ADD COLUMN spec character varying(255);

ALTER TABLE public.shopping_list_event_source
    ADD COLUMN meal_id character varying(36),
    ADD COLUMN spec character varying(255);
