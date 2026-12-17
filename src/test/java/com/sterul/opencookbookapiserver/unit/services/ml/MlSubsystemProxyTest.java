package com.sterul.opencookbookapiserver.unit.services.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemProxy;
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

    private MlSubsystemProxy proxyAnsweringHealthWith(String json) throws IOException {
        subsystem = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        subsystem.createContext("/api/v1/health", exchange -> {
            var body = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        subsystem.start();

        var configuration = new OpencookbookConfiguration();
        configuration.getMl().setServiceUrl("http://127.0.0.1:" + subsystem.getAddress().getPort());
        return new MlSubsystemProxy(configuration);
    }
}
