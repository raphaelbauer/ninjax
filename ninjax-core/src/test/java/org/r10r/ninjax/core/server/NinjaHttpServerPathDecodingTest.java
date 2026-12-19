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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.AssetsController;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Runs a real NinjaHttpServer, because the JDK HttpServer decides whether the path is decoded.
 */
class NinjaHttpServerPathDecodingTest {

    private static NinjaHttpServer server;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startServer() throws Exception {
        var properties = new NinjaProperties(Map.of(
                "ninja.port", "0", // the operating system picks a free port
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));

        var router = new Router();
        router.GET("/p/{v}").with(request -> Result.ok(
                request.getPathParameter("v").orElse("<invalid>") + "|" + request.getRequestPath()));
        router.GET("/assets/{fileName: .*}").with(new AssetsController()::serveStatic);
        server = new NinjaHttpServer(router, properties);
    }

    @AfterAll
    static void stopServer() {
        server.stop();
    }

    @Test
    void pathParameter_isDecodedExactlyOnce() throws Exception {
        // when
        HttpResponse<String> response = get("/p/100%2525");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("100%25|/p/100%2525");
    }

    @Test
    void plusInPath_staysPlus() throws Exception {
        // when
        HttpResponse<String> response = get("/p/a+b");

        // then
        assertThat(response.body()).isEqualTo("a+b|/p/a+b");
    }

    @Test
    void encodedSlash_doesNotSplitTheSegment() throws Exception {
        // when
        HttpResponse<String> response = get("/p/a%2Fb");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("a/b|/p/a%2Fb");
    }

    @Test
    void encodedPercent_isNotAServerError() throws Exception {
        // when
        HttpResponse<String> response = get("/p/100%25");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("100%|/p/100%25");
    }

    @Test
    void asset_isServed() throws Exception {
        // when
        HttpResponse<String> response = get("/assets/hello.txt");

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("hello world");
    }

    @Test
    void asset_withTheEtagOfTheLastResponse_returns304WithoutBody() throws Exception {
        // given
        String etag = get("/assets/hello.txt").headers().firstValue("ETag").orElseThrow();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + "/assets/hello.txt"))
                .header("If-None-Match", etag)
                .GET()
                .build();

        // when
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(response.statusCode()).isEqualTo(304);
        assertThat(response.body()).isEmpty();
        assertThat(response.headers().firstValue("ETag")).hasValue(etag);
    }

    @Test
    void assetPath_withEncodedBackslashes_cannotReadFilesOutsideTheAssetsFolder() throws Exception {
        // when: "..\conf\application.conf", which used to return conf/application.conf with application.secret
        HttpResponse<String> response = get("/assets/..%5Cconf%5Capplication.conf");

        // then
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain("one=test");
    }

    private HttpResponse<String> get(String rawPath) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + rawPath)).GET().build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
