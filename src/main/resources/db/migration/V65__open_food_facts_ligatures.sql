-- So that "oeuf" finds "Œuf", like in the search of the catalogue.
CREATE OR REPLACE FUNCTION public.open_food_facts_plain(written text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN translate(replace(replace(replace(lower(written), 'œ', 'oe'), 'æ', 'ae'), 'ß', 'ss'),
        'àáâãäåāăąạảçćĉčđďðèéêëēĕėęěĝğģĥìíîïīĭįıķĺļľłñńņňòóôõöøōŏőŕřśŝşșšţťțùúûüūŭůűųŵýÿŷźżž./\@_+-',
        'aaaaaaaaaaaccccdddeeeeeeeeeggghiiiiiiiikllllnnnnooooooooorrssssstttuuuuuuuuuwyyyzzz       ');

-- The index still has the words as they were; the data is downloaded again.
TRUNCATE public.open_food_facts_product, public.open_food_facts_release;
