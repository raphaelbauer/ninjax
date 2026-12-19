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
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Urlencoded forms on Jetty are parsed by ninjax-core's FormParser, with the default limits (10 MiB body,
 * 1000 fields).
 */
class NinjaJettyFormTest {

    private static NinjaJetty server;
    private static final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startJetty() {
        var properties = new NinjaProperties(Map.of(
                "ninja.port", "0", // the operating system picks a free port
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));

        var router = new Router();
        router.POST("/form").with(NinjaJettyFormTest::describeParameters);
        router.PATCH("/form").with(NinjaJettyFormTest::describeParameters);
        server = new NinjaJetty(router, properties);
    }

    @AfterAll
    static void stopServer() {
        // close the client first: Jetty waits up to 1 s for idle keep-alive connections when it stops
        httpClient.close();
        server.stop();
    }

    @Test
    void urlEncodedForm_isMergedWithTheQueryString() throws Exception {
        // when
        HttpResponse<String> response = send("POST", "/form?source=query&tag=q", "tag=b%26c&title=Buy+milk");

        // then query parameters come first, like on the JDK server
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("source=[query] tag=[q, b&c] title=[Buy milk]");
    }

    @Test
    void urlEncodedPatchForm_isParsed_likeOnTheJdkServer() throws Exception {
        // when
        HttpResponse<String> response = send("PATCH", "/form", "title=Buy+milk");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("title=[Buy milk]");
    }

    @Test
    void urlEncodedFormWithManyRepeatedKeys_isRejectedWith413_insteadOfKeepingAThreadBusy() throws Exception {
        // given 400 KB of "a=1&a=1&...": Jetty's own parser needed seconds for this, minutes for a few MiB
        String body = "a=1&".repeat(100_000);

        // when
        HttpResponse<String> response = send("POST", "/form", body);

        // then
        assertThat(response.statusCode()).isEqualTo(413);
    }

    @Test
    void urlEncodedFormWithExactly1000Fields_isAccepted() throws Exception {
        // when
        HttpResponse<String> response = send("POST", "/form", "a=1&".repeat(1000));

        // then
        assertThat(response.statusCode()).isEqualTo(200);
    }

    private static Result describeParameters(Request request) {
        StringBuilder description = new StringBuilder();
        request.getParameters().getParameters().forEach((name, values) ->
                description.append(description.isEmpty() ? "" : " ").append(name).append("=").append(values));
        return Result.ok(description.length() > 200 ? "many" : description.toString());
    }

    private HttpResponse<String> send(String method, String path, String urlEncodedBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .method(method, HttpRequest.BodyPublishers.ofString(urlEncodedBody))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
