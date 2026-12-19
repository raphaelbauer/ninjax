/*
 * Copyright (C) the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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

    @Test
    void stop_letsARunningRequestFinish() throws Exception {
        // given a request that takes longer than the old grace period of one second
        CountDownLatch controllerEntered = new CountDownLatch(1);
        router.GET("/slow").with(request -> {
            controllerEntered.countDown();
            sleep(1500);
            return Result.ok("finished");
        });
        NinjaServer server = new NinjaJetty(router, propertiesWithPort(0));
        try (HttpClient client = HttpClient.newHttpClient()) {
            CompletableFuture<HttpResponse<String>> response = client.sendAsync(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + "/slow")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(controllerEntered.await(5, TimeUnit.SECONDS)).isTrue();

            // when
            server.stop();

            // then
            assertThat(response.get(5, TimeUnit.SECONDS).body()).isEqualTo("finished");
        }
    }

    @Test
    void stop_whileAnotherThreadIsStopping_returnsOnlyOnceTheServerIsStopped() throws Exception {
        // given a running request and another thread (like the shutdown hook) that is stopping the server
        CountDownLatch controllerEntered = new CountDownLatch(1);
        AtomicBoolean controllerFinished = new AtomicBoolean(false);
        router.GET("/slow").with(request -> {
            controllerEntered.countDown();
            sleep(1000);
            controllerFinished.set(true);
            return Result.ok("finished");
        });
        NinjaServer server = new NinjaJetty(router, propertiesWithPort(0));
        try (HttpClient client = HttpClient.newHttpClient()) {
            client.sendAsync(HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + "/slow")).build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(controllerEntered.await(5, TimeUnit.SECONDS)).isTrue();
            Thread otherThread = Thread.ofVirtual().start(server::stop);
            Thread.sleep(200);

            // when
            server.stop();

            // then code after stop() (e.g. closing the database pools) runs after the request finished
            assertThat(controllerFinished.get()).isTrue();
            assertThat(otherThread.join(Duration.ofSeconds(5))).isTrue();
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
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
