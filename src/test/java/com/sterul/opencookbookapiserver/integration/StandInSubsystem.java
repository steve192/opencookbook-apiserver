package com.sterul.opencookbookapiserver.integration;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** A machine learning subsystem that runs one type of job and finishes each with the same result. */
final class StandInSubsystem {

    private final HttpServer server;
    private volatile String submitted;

    StandInSubsystem(String jobType, String resultJson) {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/api/v1/health",
                exchange -> answer(exchange, "{\"job_types\": [{\"job_type\": \"" + jobType + "\"}]}"));
        server.createContext("/api/v1/jobs", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                submitted = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            }
            answer(exchange, "{\"job_id\": \"remote-1\", \"status\": \"completed\", \"result\": " + resultJson + "}");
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
