-- Every change somebody made through the API and how it ended, for debugging and observability (docs/audit-log.md).
-- Holds ids, enums, numbers and hosts only. Kept for a year; an account's entries stay, without the account.
CREATE SEQUENCE IF NOT EXISTS public.audit_log_seq INCREMENT 1 START 1 MINVALUE 1 CACHE 1;

CREATE TABLE public.audit_log
(
    id bigint NOT NULL,
    at timestamp(6) with time zone NOT NULL,
    user_id bigint,
    household_id character varying(36),
    action character varying(48) NOT NULL,
    outcome character varying(16) NOT NULL,
    status integer NOT NULL,
    reason character varying(48),
    credential character varying(16) NOT NULL,
    target_type character varying(32),
    target_id character varying(64),
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT audit_log_pkey PRIMARY KEY (id),
    CONSTRAINT audit_log_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE SET NULL,
    CONSTRAINT audit_log_household_fkey FOREIGN KEY (household_id)
        REFERENCES public.household (id) ON DELETE SET NULL
);

CREATE INDEX audit_log_by_time ON public.audit_log (at);
CREATE INDEX audit_log_by_action ON public.audit_log (action, at);
CREATE INDEX audit_log_by_user ON public.audit_log (user_id, at);
CREATE INDEX audit_log_by_target ON public.audit_log (target_type, target_id, at);
