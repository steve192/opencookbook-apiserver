package com.sterul.opencookbookapiserver.services.openfoodfacts;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.postgresql.PGConnection;
import org.postgresql.copy.PGCopyOutputStream;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/** The only place that reads and writes the data of Open Food Facts, so that it never mixes with our own. */
@Repository
class OpenFoodFactsStore {

    private static final String COLUMNS = "barcode, name, brand, unit, package_size, portion_kind, portion_amount, scans, countries, energy_kcal, fat, saturated_fat, "
            + "carbohydrates, sugar, fibre, protein, salt";
    /** As its index has them. */
    private static final String WORDS = "to_tsvector('simple', open_food_facts_plain(coalesce(brand, '') || ' ' || name))";
    private static final int SHORTEST_WORD = 2;
    /** Shorter ones alone fit hundreds of thousands of products, which takes a second to sort. */
    private static final int SHORTEST_TELLING_WORD = 3;
    /** A running backup holds the table for minutes, and whoever searches waits behind a swap that waits for it. */
    private static final String LONGEST_WAIT_OF_SWAP = "1s";
    private static final String LOCK_NOT_AVAILABLE = "55P03";
    private static final RetryPolicy UNTIL_THE_BACKUP_IS_DONE = RetryPolicy.builder().predicate(OpenFoodFactsStore::isLockTimeout)
            .delay(Duration.ofSeconds(5)).maxRetries(120).build();

    private final JdbcClient jdbc;
    private final JdbcTemplate connections;
    private final TransactionTemplate transaction;

    OpenFoodFactsStore(JdbcClient jdbc, JdbcTemplate connections, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.connections = connections;
        this.transaction = transaction;
    }

    /** Hands over every product to store, one after the other. */
    interface Source {

        void forEach(Target target) throws IOException;
    }

    interface Target {

        void accept(OpenFoodFactsProduct product, int scans, List<String> countries) throws IOException;
    }

    /**
     * Several servers on one database would load into the same table, so one waits for the other. A server that is
     * killed frees the lock by disconnecting.
     */
    void oneAtATime(Runnable update) {
        connections.execute((ConnectionCallback<Void>) connection -> {
            var session = JdbcClient.create(new SingleConnectionDataSource(connection, true));
            session.sql("SELECT pg_advisory_lock(hashtext('open_food_facts'))").query().singleRow();
            try {
                update.run();
            } finally {
                session.sql("SELECT pg_advisory_unlock(hashtext('open_food_facts'))").query().singleRow();
            }
            return null;
        });
    }

    Optional<OpenFoodFactsRelease> release() {
        return jdbc.sql("SELECT sha256, exported, products, download_url FROM open_food_facts_release").query(OpenFoodFactsRelease.class).optional();
    }

    Optional<OpenFoodFactsProduct> find(String barcode) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM open_food_facts_product WHERE barcode = :barcode")
                .param("barcode", barcode).query(OpenFoodFactsStore::product).optional();
    }

    /**
     * Those that have words starting with each of the typed ones: first what is sold in one of the countries, and the
     * most scanned first.
     */
    List<OpenFoodFactsProduct> search(String text, String[] countries, int limit) {
        var words = Arrays.stream(text.split("[^\\p{L}\\p{N}]+")).filter(word -> word.length() >= SHORTEST_WORD).toList();
        if (words.stream().noneMatch(word -> word.length() >= SHORTEST_TELLING_WORD)) {
            return List.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM open_food_facts_product"
                        + " WHERE " + WORDS + " @@ to_tsquery('simple', open_food_facts_plain(:words))"
                        + " ORDER BY countries && CAST(:countries AS text[]) DESC, scans DESC, barcode LIMIT :limit")
                .param("words", words.stream().map(word -> word + ":*").collect(Collectors.joining(" & ")))
                .param("countries", countries).param("limit", limit).query(OpenFoodFactsStore::product).list();
    }

    /** Fills a table beside the one in use and swaps them at the end, so nobody has to wait or misses a product. */
    void replace(OpenFoodFactsRelease release, Source source) {
        dropUnfinished();
        try {
            connections.execute("CREATE UNLOGGED TABLE open_food_facts_product_next (LIKE open_food_facts_product)");
            copy(source);
            connections.execute("ALTER TABLE open_food_facts_product_next ADD CONSTRAINT open_food_facts_product_next_pkey PRIMARY KEY (barcode)");
            connections.execute("CREATE INDEX open_food_facts_product_next_by_word ON open_food_facts_product_next USING gin (" + WORDS + ")");
            connections.execute("ANALYZE open_food_facts_product_next");
            new RetryTemplate(UNTIL_THE_BACKUP_IS_DONE).invoke(() -> swapIn(release));
        } catch (RuntimeException e) {
            try {
                dropUnfinished();
            } catch (DataAccessException left) {
                e.addSuppressed(left);
            }
            throw e;
        }
    }

    private void swapIn(OpenFoodFactsRelease release) {
        transaction.executeWithoutResult(status -> {
            connections.execute("SET LOCAL lock_timeout = '" + LONGEST_WAIT_OF_SWAP + "'");
            connections.execute("DROP TABLE open_food_facts_product");
            connections.execute("ALTER TABLE open_food_facts_product_next RENAME TO open_food_facts_product");
            connections.execute("ALTER INDEX open_food_facts_product_next_pkey RENAME TO open_food_facts_product_pkey");
            connections.execute("ALTER INDEX open_food_facts_product_next_by_word RENAME TO open_food_facts_product_by_word");
            connections.execute("DELETE FROM open_food_facts_release");
            jdbc.sql("INSERT INTO open_food_facts_release (sha256, exported, products, download_url) "
                            + "VALUES (:sha256, :exported, :products, :downloadUrl)")
                    .paramSource(release).update();
        });
    }

    private static boolean isLockTimeout(Throwable failure) {
        return failure instanceof DataAccessException refused && refused.getRootCause() instanceof SQLException cause
                && LOCK_NOT_AVAILABLE.equals(cause.getSQLState());
    }

    /** @return whether there was anything */
    boolean clear() {
        dropUnfinished();
        if (release().isEmpty()) {
            return false;
        }
        connections.execute("TRUNCATE open_food_facts_product, open_food_facts_release");
        return true;
    }

    /** Of a load that failed or that a restart broke off. */
    private void dropUnfinished() {
        connections.execute("DROP TABLE IF EXISTS open_food_facts_product_next");
    }

    private void copy(Source source) {
        connections.execute((ConnectionCallback<Void>) connection -> {
            try (var target = new BufferedWriter(new OutputStreamWriter(new PGCopyOutputStream(connection.unwrap(PGConnection.class),
                    "COPY open_food_facts_product_next (" + COLUMNS + ") FROM STDIN WITH (FORMAT csv)"), StandardCharsets.UTF_8))) {
                source.forEach((product, scans, countries) -> target.write(line(product, scans, countries)));
            } catch (IOException e) {
                throw new SQLException("Could not store the products", e);
            }
            return null;
        });
    }

    private static String line(OpenFoodFactsProduct product, int scans, List<String> countries) {
        var nutrients = product.nutrients();
        var portion = product.portion() == null ? new PortionSize() : product.portion();
        return Stream.of(product.barcode(), quoted(product.name()), quoted(product.brand()), product.unit(), product.packageSize(),
                        portion.getKind(), portion.getAmount(), scans,
                        quoted(countries.stream().map(OpenFoodFactsStore::arrayElement).collect(Collectors.joining(",", "{", "}"))),
                        nutrients.getEnergyKcal(), nutrients.getFat(), nutrients.getSaturatedFat(), nutrients.getCarbohydrates(),
                        nutrients.getSugar(), nutrients.getFibre(), nutrients.getProtein(), nutrients.getSalt())
                .map(value -> Objects.toString(value, "")).collect(Collectors.joining(",", "", "\n"));
    }

    private static String arrayElement(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static String quoted(String text) {
        return text == null ? null : '"' + text.replace("\"", "\"\"") + '"';
    }

    private static OpenFoodFactsProduct product(ResultSet row, int index) throws SQLException {
        var portionKind = row.getString("portion_kind");
        return new OpenFoodFactsProduct(row.getString("barcode"), row.getString("name"), row.getString("brand"),
                DiaryUnit.valueOf(row.getString("unit")), row.getObject("package_size", Float.class),
                portionKind == null ? null : new PortionSize(PortionKind.valueOf(portionKind), row.getFloat("portion_amount")),
                NutrientValues.builder()
                        .energyKcal(row.getFloat("energy_kcal"))
                        .fat(row.getFloat("fat"))
                        .saturatedFat(row.getObject("saturated_fat", Float.class))
                        .carbohydrates(row.getFloat("carbohydrates"))
                        .sugar(row.getObject("sugar", Float.class))
                        .fibre(row.getObject("fibre", Float.class))
                        .protein(row.getFloat("protein"))
                        .salt(row.getObject("salt", Float.class))
                        .build());
    }
}
