package org.r10r.ninjax.jetty;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;
import org.r10r.ninjax.core.server.NinjaServer;

class NinjaJettyLifecycleTest {

    private final Router router = new Router();

    NinjaJettyLifecycleTest() {
        router.GET("/").with(request -> Result.ok("running"));
    }

    @Test
    void constructor_returnsOnceTheServerAcceptsRequests() throws Exception {
        try (NinjaServer server = new NinjaJetty(router, propertiesWithPort(0))) {
            // when
            HttpResponse<String> response = get(server.port());

            // then
            assertThat(server.port()).isGreaterThan(0);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo("running");
        }
    }

    @Test
    void stop_releasesTheJoiningThread_andClosesThePort() throws Exception {
        // given
        NinjaServer server = new NinjaJetty(router, propertiesWithPort(0));
        int port = server.port();
        Thread joiningThread = Thread.ofVirtual().start(() -> {
            try {
                server.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        // when
        server.stop();
        server.stop(); // a second call does nothing

        // then
        assertThat(joiningThread.join(Duration.ofSeconds(5))).isTrue();
        assertThrows(IOException.class, () -> new Socket("localhost", port).close());
    }

    @Test
    void portInUse_failsWithTheRequestedPort() {
        try (NinjaServer first = new NinjaJetty(router, propertiesWithPort(0))) {
            // when
            var exception = assertThrows(IllegalStateException.class,
                    () -> new NinjaJetty(router, propertiesWithPort(first.port())));

            // then
            assertThat(exception).hasMessageThat().contains(String.valueOf(first.port()));
        }
    }

    private static NinjaProperties propertiesWithPort(int port) {
        return new NinjaProperties(Map.of(
                "ninja.port", String.valueOf(port),
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));
    }

    private static HttpResponse<String> get(int port) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                    .timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
