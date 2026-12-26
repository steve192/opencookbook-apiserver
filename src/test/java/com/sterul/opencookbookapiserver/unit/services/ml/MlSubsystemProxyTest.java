package com.sterul.opencookbookapiserver.unit.services.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.ml.ScanOutcome;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemProxy;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class MlSubsystemProxyTest {

    private HttpServer subsystem;

    @AfterEach
    void stopTheStandIn() {
        subsystem.stop(0);
    }

    @Test
    void healthListsTheJobTypesOnOffer() throws IOException {
        var proxy = proxyAnsweringHealthWith("{\"job_types\": [{\"job_type\": \"ingredient_scan\"}]}");

        assertEquals(Set.of("ingredient_scan"), proxy.health());
    }

    @Test
    void anOddlyShapedHealthAnswerIsASubsystemFailure() throws IOException {
        var proxy = proxyAnsweringHealthWith("{\"job_types\": \"ingredient_scan\"}");

        assertThrows(MlSubsystemException.class, proxy::health);
    }

    @Test
    void theOutcomeOfAScanIsReportedInTheSubsystemsShape() throws IOException {
        var received = new AtomicReference<String>();
        startStandIn();
        subsystem.createContext("/api/v1/jobs/remote-1/outcome", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        var recipe = Recipe.builder()
                .title("Pancakes")
                .servings(4)
                .neededIngredients(List.of(IngredientNeed.detached(200f, "g", "Flour", "sifted")))
                .preparationSteps(List.of("Mix."))
                .build();

        proxy().reportOutcome("remote-1", ScanOutcome.of(recipe, Map.of("steps", List.of())));

        assertEquals("{\"recipe\":{\"title\":\"Pancakes\",\"servings\":4,"
                + "\"ingredients\":[{\"amount\":200.0,\"unit\":\"g\",\"name\":\"Flour\",\"note\":\"sifted\"}],"
                + "\"preparationSteps\":[\"Mix.\"]},\"blocks\":{\"steps\":[]}}", received.get());
    }

    @Test
    void theDeletionPageIsOnlyThereForSomebodyWhoDonated() throws IOException {
        startStandIn();
        subsystem.createContext("/api/v1/training-data", exchange -> {
            var donated = "submitter=17".equals(exchange.getRequestURI().getQuery());
            answer(exchange, donated
                    ? "{\"deletion_page\": \"https://scans.example/donated-scans/\"}"
                    : "{\"deletion_page\": null}");
        });

        assertEquals(Optional.of("https://scans.example/donated-scans/"), proxy().donationDeletionPage(17));
        assertEquals(Optional.empty(), proxy().donationDeletionPage(18));
    }

    @Test
    void aRunningScanSaysWhenItReadsHandwriting() throws IOException {
        startStandIn();
        subsystem.createContext("/api/v1/jobs/handwritten",
                exchange -> answer(exchange, "{\"status\": \"processing\", \"stage\": \"handwriting\"}"));
        subsystem.createContext("/api/v1/jobs/printed",
                exchange -> answer(exchange, "{\"status\": \"processing\", \"stage\": null}"));

        assertTrue(proxy().fetch("handwritten").readingHandwriting());
        assertFalse(proxy().fetch("printed").readingHandwriting());
    }

    private MlSubsystemProxy proxyAnsweringHealthWith(String json) throws IOException {
        startStandIn();
        subsystem.createContext("/api/v1/health", exchange -> answer(exchange, json));
        return proxy();
    }

    private static void answer(HttpExchange exchange, String json) throws IOException {
        var body = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        try (var out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private void startStandIn() throws IOException {
        subsystem = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        subsystem.start();
    }

    private MlSubsystemProxy proxy() {
        var configuration = new OpencookbookConfiguration();
        configuration.getMl().setServiceUrl("http://127.0.0.1:" + subsystem.getAddress().getPort());
        return new MlSubsystemProxy(configuration);
    }
}
