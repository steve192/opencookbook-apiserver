-- Cancelling is the same action for recipe and ingredient scans.
UPDATE public.audit_log SET action = 'SCAN_CANCELLED' WHERE action = 'RECIPE_SCAN_CANCELLED';
