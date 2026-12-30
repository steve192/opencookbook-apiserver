package com.sterul.opencookbookapiserver.integration;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** A machine learning subsystem that finishes every job at once, with the same result for each of its type. */
final class StandInSubsystem {

    private final HttpServer server;
    private volatile String submitted;
    private volatile String result;

    /** @param results as JSON, by type of job; any other job gets an empty one */
    StandInSubsystem(Map<String, String> results) {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        var jobTypes = results.keySet().stream()
                .map(jobType -> "{\"job_type\": \"" + jobType + "\"}")
                .collect(Collectors.joining(","));
        server.createContext("/api/v1/health", exchange -> answer(exchange, "{\"job_types\": [" + jobTypes + "]}"));
        server.createContext("/api/v1/jobs", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                submitted = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                result = results.entrySet().stream()
                        .filter(jobType -> submitted.contains(jobType.getKey()))
                        .findFirst().map(Map.Entry::getValue).orElse("{}");
            }
            answer(exchange, "{\"job_id\": \"remote-1\", \"status\": \"completed\", \"result\": " + result + "}");
        });
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** The body of the last submission. */
    String submitted() {
        return submitted;
    }

    void stop() {
        server.stop(0);
    }

    private static void answer(HttpExchange exchange, String json) throws IOException {
        var body = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        try (var out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
