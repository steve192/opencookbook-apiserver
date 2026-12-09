package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * The address a rate limit counts, as the server sees it behind the CookPal proxy. A real server, as Tomcat itself reads
 * the forwarded headers: this test connects from loopback, an address it trusts as a proxy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opencookbook.rate-limits.guessable.anonymous-per-hour=1")
@ActiveProfiles("integration-test")
class ClientAddressIntegrationTest extends IntegrationTestBase {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Test
    void eachAddressTheProxyForwardsHasABudgetOfItsOwn() throws Exception {
        assertEquals(List.of(401, 429, 401), List.of(
                failedSignIn("X-Forwarded-For", "198.51.100.1"),
                failedSignIn("X-Forwarded-For", "198.51.100.1"),
                failedSignIn("X-Forwarded-For", "198.51.100.2")));
    }

    @Test
    void theForwardedHeaderCannotChooseTheAddress() throws Exception {
        assertEquals(List.of(401, 429), List.of(
                failedSignIn("X-Forwarded-For", "198.51.100.3", "Forwarded", "for=198.51.100.4"),
                failedSignIn("X-Forwarded-For", "198.51.100.3", "Forwarded", "for=198.51.100.5")));
    }

    private int failedSignIn(String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/users/login"))
                .header("Content-Type", "application/json").headers(headers)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"emailAddress\":\"nobody@example.invalid\",\"password\":\"wrong\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
