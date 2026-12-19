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
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Request data that only a real NinjaJetty can provide, and the 405 response over real HTTP.
 */
class NinjaJettyRequestTest {

    private static NinjaJetty server;
    private static final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startServer() {
        Router router = new Router();
        router.GET("/remote-address").with(request -> Result.ok(request.getRemoteAddress()));
        router.POST("/form").with(request -> Result.ok());

        NinjaProperties ninjaProperties = new NinjaProperties(Map.of(
                "ninja.port", "0", // the operating system picks a free port
                "application.secret", Base64.getEncoder().encodeToString(new byte[32])));
        server = new NinjaJetty(router, ninjaProperties);
    }

    @AfterAll
    static void stopServer() {
        // close the client first: Jetty waits up to 1 s for idle keep-alive connections when it stops
        httpClient.close();
        server.stop();
    }

    @Test
    void remoteAddress_isTheIpAddressOfTheClient() throws Exception {
        // when
        HttpResponse<String> response = send("GET", "/remote-address");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("127.0.0.1");
    }

    @Test
    void getToAPathWithAPostRouteOnly_returns405WithAllowHeader() throws Exception {
        // when
        HttpResponse<String> response = send("GET", "/form");

        // then
        assertThat(response.statusCode()).isEqualTo(405);
        assertThat(response.headers().firstValue("Allow")).hasValue("POST");
    }

    @Test
    void withoutBrackets_removesTheBracketsJettyPutsAroundIpv6Addresses() {
        assertThat(JettyServerRequest.withoutBrackets("[0:0:0:0:0:0:0:1]")).isEqualTo("0:0:0:0:0:0:0:1");
        assertThat(JettyServerRequest.withoutBrackets("127.0.0.1")).isEqualTo("127.0.0.1");
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
