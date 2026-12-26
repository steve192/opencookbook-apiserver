-- Accounts that are gone and that the machine learning subsystem still has to hear of. With an
-- email address, their donated scans stay there and that address can have them deleted later.
CREATE TABLE public.ml_erased_account
(
    user_id       bigint NOT NULL,
    email_address character varying(255),
    CONSTRAINT ml_erased_account_pkey PRIMARY KEY (user_id)
);
