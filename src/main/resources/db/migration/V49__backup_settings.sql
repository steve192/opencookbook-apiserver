-- When the server takes backups by itself: exactly one row. The backups are files; no table lists them.
CREATE TABLE public.backup_settings
(
    id bigint NOT NULL,
    rhythm character varying(16) NOT NULL,
    -- Used by the weekly rhythm only.
    day_of_week character varying(16) NOT NULL,
    time_of_day time(6) without time zone NOT NULL,
    -- The zone the time is meant in, so it stays put when the clocks change.
    time_zone character varying(64) NOT NULL,
    content character varying(32) NOT NULL,
    -- Readable, because every backup is encrypted with it. Null leaves backups unencrypted.
    password character varying(100),
    kept_backups integer NOT NULL,
    changed_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT backup_settings_pkey PRIMARY KEY (id),
    CONSTRAINT backup_settings_single_row CHECK (id = 1),
    CONSTRAINT backup_settings_kept CHECK (kept_backups > 0)
);

INSERT INTO public.backup_settings (id, rhythm, day_of_week, time_of_day, time_zone, content, kept_backups, changed_at)
VALUES (1, 'OFF', 'MONDAY', '03:00', 'UTC', 'DATABASE_AND_IMAGES', 7, now());
