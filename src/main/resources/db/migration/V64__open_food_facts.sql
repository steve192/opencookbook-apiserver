-- Data from Open Food Facts (ODbL), kept apart from diary_food: no table, view or key may hold both.
-- Downloaded again whenever it is missing, so nothing is lost without a write-ahead log.
CREATE UNLOGGED TABLE public.open_food_facts_product
(
    -- EAN-8 or EAN-13; an UPC-A gets a leading zero.
    barcode character varying(13) NOT NULL,
    name character varying(150) NOT NULL,
    brand character varying(100),
    unit character varying(16) NOT NULL,
    package_size real,
    -- How many people scanned it there lately.
    scans integer NOT NULL,
    -- Where it is sold, as Open Food Facts names countries: united-kingdom.
    countries text[] NOT NULL,
    energy_kcal real NOT NULL,
    fat real NOT NULL,
    saturated_fat real,
    carbohydrates real NOT NULL,
    sugar real,
    fibre real,
    protein real NOT NULL,
    salt real,
    CONSTRAINT open_food_facts_product_pkey PRIMARY KEY (barcode)
);

-- What the table above holds: one row, or none while there is nothing in it.
CREATE UNLOGGED TABLE public.open_food_facts_release
(
    sha256 character varying(64) NOT NULL,
    exported date NOT NULL,
    products integer NOT NULL,
    download_url text NOT NULL
);

-- So that "Musli" finds "Müsli", and "Oetker" finds "Dr.Oetker", which would be one word like the name of a website.
CREATE FUNCTION public.open_food_facts_plain(written text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN translate(lower(written),
        'àáâãäåāăąçćčďèéêëēęěìíîïīłñńňòóôõöøōőřśšşșťţțùúûüūůűýÿžźż./\@_+-',
        'aaaaaaaaacccdeeeeeeeiiiiilnnnoooooooorsssstttuuuuuuuyyzzz       ');

CREATE INDEX open_food_facts_product_by_word ON public.open_food_facts_product USING gin
    (to_tsvector('simple', public.open_food_facts_plain(coalesce(brand, '') || ' ' || name)));

ALTER TABLE public.diary_entry
    -- The Open Food Facts product it was, which may be gone from there by now.
    ADD COLUMN open_food_facts_barcode character varying(13);

ALTER TABLE public.cooked_dish_ingredient
    -- The Open Food Facts product that was used, as it was then. All null for none.
    ADD COLUMN open_food_facts_barcode character varying(13),
    ADD COLUMN open_food_facts_name character varying(251),
    ADD COLUMN open_food_facts_unit character varying(16),
    ADD COLUMN open_food_facts_package_size real,
    ADD COLUMN energy_kcal real,
    ADD COLUMN energy_kj real,
    ADD COLUMN fat real,
    ADD COLUMN saturated_fat real,
    ADD COLUMN carbohydrates real,
    ADD COLUMN sugar real,
    ADD COLUMN fibre real,
    ADD COLUMN protein real,
    ADD COLUMN salt real,
    ADD CONSTRAINT cooked_dish_ingredient_one_product CHECK (diary_food_id IS NULL OR open_food_facts_barcode IS NULL);
