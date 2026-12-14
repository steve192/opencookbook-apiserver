-- The API level the app sent with this sign in or renewal, for the admin's view of which app levels are in use.
-- Null when it sent none: apps from before API levels and the admin panel.
ALTER TABLE public.refresh_token ADD COLUMN api_level integer;
