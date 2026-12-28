-- Who may use a feature that is still being tried out. A feature without a row is nobody's.
CREATE TABLE public.feature_release
(
    feature character varying(32) NOT NULL,
    audience character varying(16) NOT NULL,
    CONSTRAINT feature_release_pkey PRIMARY KEY (feature)
);

CREATE TABLE public.feature_tester
(
    feature character varying(32) NOT NULL,
    user_id bigint NOT NULL,
    since timestamp(6) with time zone NOT NULL,
    CONSTRAINT feature_tester_pkey PRIMARY KEY (feature, user_id),
    CONSTRAINT feature_tester_user_fkey FOREIGN KEY (user_id)
        REFERENCES public.cookpal_user (user_id) ON DELETE CASCADE
);
CREATE INDEX feature_tester_by_user ON public.feature_tester (user_id);
