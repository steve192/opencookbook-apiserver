-- Run by Hibernate after it creates the schema from the entities. In production V38 and V49 insert these rows.
INSERT INTO instance_settings (id, signup_mode, product_confirmations) VALUES (1, 'OPEN', 3);
INSERT INTO backup_settings (id, rhythm, day_of_week, time_of_day, time_zone, content, kept_backups, changed_at) VALUES (1, 'OFF', 'MONDAY', '03:00', 'UTC', 'DATABASE_AND_IMAGES', 7, CURRENT_TIMESTAMP);
