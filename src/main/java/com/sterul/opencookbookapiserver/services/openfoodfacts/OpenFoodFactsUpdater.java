package com.sterul.opencookbookapiserver.services.openfoodfacts;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.services.VerifiedDownloads;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Keeps the data of Open Food Facts as current as its source, and removes it when it is turned off. */
@Service
@Slf4j
public class OpenFoodFactsUpdater {

    private static final String MANIFEST = "products.json";
    /** Always the same file, so a server that is killed while it downloads leaves at most one. */
    private static final Path DOWNLOAD = Path.of(System.getProperty("java.io.tmpdir"), "open-food-facts-products");
    private static final Duration PAUSE_AFTER_FAILURE = Duration.ofDays(1);

    private final OpenFoodFactsStore store;
    private final VerifiedDownloads downloads;
    private final ObjectMapper json;
    private final OpencookbookConfiguration.OpenFoodFacts configuration;
    private final Clock clock;
    private volatile Failure lastFailure;

    public OpenFoodFactsUpdater(OpenFoodFactsStore store, VerifiedDownloads downloads, ObjectMapper json,
            OpencookbookConfiguration configuration, Clock clock) {
        this.store = store;
        this.downloads = downloads;
        this.json = json;
        this.configuration = configuration.getOpenFoodFacts();
        this.clock = clock;
    }

    private record Manifest(String file, String sha256, LocalDate exported, int products, String downloadPage) {

        /** A mirror may lack something, which has to show before the download. */
        private Manifest {
            Stream.of(file, sha256, exported, downloadPage).forEach(Objects::requireNonNull);
            if (!downloadPage.startsWith("https://")) {
                throw new IllegalArgumentException("People open the page of the download");
            }
        }
    }

    private record Failure(String sha256, Instant at) {
    }

    private record Line(String barcode, String name, String brand, String unit, Float packageSize, String servingKind,
            Float servingSize, int scans, List<String> countries, Float energyKcal, Float fat, Float saturatedFat, Float carbohydrates, Float sugar,
            Float fibre, Float protein, Float salt) {

        OpenFoodFactsProduct toProduct() {
            return new OpenFoodFactsProduct(barcode, name, brand, DiaryUnit.ofSymbol(unit), packageSize,
                    portion(),
                    new NutrientValues(energyKcal, null, fat, saturatedFat, carbohydrates, sugar, fibre, protein, salt));
        }

        /** A newer file may count in something this server does not know yet. */
        private PortionSize portion() {
            return Optional.ofNullable(servingKind).flatMap(PortionKind::ofUnitKey).map(kind -> new PortionSize(kind, servingSize)).orElse(null);
        }
    }

    public void update() {
        try {
            store.oneAtATime(this::updateNow);
        } catch (DataAccessException e) {
            tryLater(e);
        }
    }

    private void updateNow() {
        try {
            if (!configuration.isEnabled()) {
                removeData();
                return;
            }
            var offered = json.readValue(downloads.text(configuration.getSourceUrl() + "/" + MANIFEST), Manifest.class);
            if (!isLoaded(offered) && !failedLately(offered)) {
                load(offered);
            }
        } catch (IOException | JacksonException | DataAccessException | TransactionException e) {
            tryLater(e);
        }
    }

    private static void tryLater(Exception failure) {
        log.warn("Could not update the data of Open Food Facts, trying again later: {}", failure.toString());
    }

    private boolean isLoaded(Manifest offered) {
        return store.release().filter(release -> release.sha256().equals(offered.sha256())).isPresent();
    }

    /** Loading it again every hour would fill a disk that is too small again and again. */
    private boolean failedLately(Manifest offered) {
        return lastFailure != null && lastFailure.sha256().equals(offered.sha256())
                && clock.instant().isBefore(lastFailure.at().plus(PAUSE_AFTER_FAILURE));
    }

    private void removeData() {
        if (store.clear()) {
            log.info("Removed the data of Open Food Facts, which is turned off");
        }
    }

    private void load(Manifest offered) throws IOException {
        try {
            downloads.file(configuration.getSourceUrl() + "/" + offered.file(), offered.sha256(), DOWNLOAD);
            lastFailure = new Failure(offered.sha256(), clock.instant());
            store.replace(new OpenFoodFactsRelease(offered.sha256(), offered.exported(), offered.products(), offered.downloadPage()),
                    this::read);
            lastFailure = null;
            log.info("Loaded {} products of Open Food Facts, exported on {}", offered.products(), offered.exported());
        } finally {
            Files.deleteIfExists(DOWNLOAD);
        }
    }

    private void read(OpenFoodFactsStore.Target target) throws IOException {
        try (var lines = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(DOWNLOAD)), StandardCharsets.UTF_8))) {
            var sourceAndLicence = lines.readLine();
            if (sourceAndLicence == null) {
                throw new EOFException("The file with the products is empty");
            }
            for (var line = lines.readLine(); line != null; line = lines.readLine()) {
                var product = json.readValue(line, Line.class);
                target.accept(product.toProduct(), product.scans(), Objects.requireNonNullElse(product.countries(), List.of()));
            }
        }
    }
}
