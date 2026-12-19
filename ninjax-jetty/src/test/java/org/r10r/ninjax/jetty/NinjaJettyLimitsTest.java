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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;
import org.r10r.ninjax.core.server.NinjaServer;

/**
 * Jetty handles requests like the JDK server: on virtual threads, with at most ninja.http.maxConcurrentRequests
 * at the same time.
 */
class NinjaJettyLimitsTest {

    private final Router router = new Router();
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private NinjaServer server;

    @AfterEach
    void stopServer() {
        // close the client first: Jetty waits up to 1 s for idle keep-alive connections when it stops
        httpClient.close();
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void controller_runsOnAVirtualThread() throws Exception {
        // given
        router.GET("/thread").with(request -> Result.ok("virtual=" + Thread.currentThread().isVirtual()));
        server = new NinjaJetty(router, properties(Map.of()));

        // when
        HttpResponse<String> response = httpClient.send(get("/thread"), HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.body()).isEqualTo("virtual=true");
    }

    @Test
    void requestBeyondMaxConcurrentRequests_isAnsweredWith503() throws Exception {
        // given a limit of 1 and a controller that blocks until we release it
        CountDownLatch controllerEntered = new CountDownLatch(1);
        CountDownLatch releaseController = new CountDownLatch(1);
        router.GET("/block").with(request -> {
            controllerEntered.countDown();
            try {
                releaseController.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Result.ok("done");
        });
        server = new NinjaJetty(router, properties(Map.of("ninja.http.maxConcurrentRequests", "1")));

        CompletableFuture<HttpResponse<String>> firstResponse
                = httpClient.sendAsync(get("/block"), HttpResponse.BodyHandlers.ofString());
        assertThat(controllerEntered.await(5, TimeUnit.SECONDS)).isTrue();

        // when a second request arrives while the first one still holds the only permit
        HttpResponse<String> secondResponse = httpClient.send(get("/block"), HttpResponse.BodyHandlers.ofString());
        releaseController.countDown();

        // then the second one is rejected right away and the first one completes normally
        assertThat(secondResponse.statusCode()).isEqualTo(503);
        assertThat(secondResponse.body()).contains("Too many requests");
        assertThat(firstResponse.get(5, TimeUnit.SECONDS).statusCode()).isEqualTo(200);

        // and the permit is given back
        assertThat(httpClient.send(get("/block"), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);
    }

    private static NinjaProperties properties(Map<String, String> additional) {
        var values = new HashMap<>(additional);
        values.put("ninja.port", "0");
        values.put("application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28=");
        return new NinjaProperties(values);
    }

    private HttpRequest get(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path))
                .timeout(Duration.ofSeconds(5))
                .build();
    }
}
