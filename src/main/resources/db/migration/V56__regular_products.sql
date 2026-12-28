-- Regular items are learned per product, so "Zwiebel" and "Zwiebeln" count together. Until the nightly job looks each
-- name up in the catalogue, every name is its own product.
ALTER TABLE public.shopping_list_event ADD COLUMN product_key character varying(120);
UPDATE public.shopping_list_event SET product_key = name_key;
ALTER TABLE public.shopping_list_event ALTER COLUMN product_key SET NOT NULL;
CREATE INDEX shopping_list_event_by_product ON public.shopping_list_event (list_id, product_key, kind, at);

ALTER TABLE public.shopping_regular RENAME COLUMN name_key TO product_key;
ALTER TABLE public.shopping_regular RENAME CONSTRAINT shopping_regular_one_per_name TO shopping_regular_one_per_product;
