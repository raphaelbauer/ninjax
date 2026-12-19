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
package org.r10r.ninjax.core.server;

import static com.google.common.truth.Truth.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Starts a real NinjaHttpServer, because only the server decides between Content-Length and chunked encoding.
 */
class NinjaHttpServerContentLengthTest {

    private static NinjaHttpServer server;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startServer() throws Exception {
        var properties = new NinjaProperties(Map.of(
                "ninja.port", "0", // the operating system picks a free port
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));

        var router = new Router();
        router.GET("/html").with(request -> Result.builder().html("<p>ä</p>").build());
        router.GET("/empty").with(request -> Result.builder().text("").build());
        router.GET("/stream").with(request -> Result.builder()
                .stream(outputStream -> {
                    try {
                        outputStream.write("streamed".getBytes());
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                })
                .build());
        server = new NinjaHttpServer(router, properties);
    }

    @AfterAll
    static void stopServer() {
        server.stop();
    }

    @Test
    void htmlBody_isSentWithContentLength() throws Exception {
        // when
        HttpResponse<String> response = get("/html");

        // then
        assertThat(response.body()).isEqualTo("<p>ä</p>");
        assertThat(response.headers().firstValue("Content-Length")).hasValue("9");
        assertThat(response.headers().firstValue("Transfer-Encoding")).isEmpty();
    }

    @Test
    void emptyTextBody_isSentWithoutChunking() throws Exception {
        // when
        HttpResponse<String> response = get("/empty");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEmpty();
        assertThat(response.headers().firstValue("Transfer-Encoding")).isEmpty();
    }

    @Test
    void streamedBody_stillWorks() throws Exception {
        // when
        HttpResponse<String> response = get("/stream");

        // then
        assertThat(response.body()).isEqualTo("streamed");
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path)).GET().build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}

