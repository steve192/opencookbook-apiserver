-- What its readers want to remember for next time ("less salt"). Null without one.
ALTER TABLE public.recipe ADD COLUMN note character varying(2000);
