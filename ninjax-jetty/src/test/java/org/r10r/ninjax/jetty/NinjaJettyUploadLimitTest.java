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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

class NinjaJettyUploadLimitTest {

    private static final int MAX_UPLOAD_BYTES = 1024;
    private static final String BOUNDARY = "boundary123";

    private static NinjaJetty server;
    private static final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startJetty() throws Exception {
        var properties = new NinjaProperties(Map.of(
                "ninja.port", "0", // the operating system picks a free port
                "ninja.http.maxUploadBytes", String.valueOf(MAX_UPLOAD_BYTES),
                "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));

        var router = new Router();
        router.POST("/upload").with(request -> Result.ok("files=" + request.getFiles("file").size()));
        router.POST("/form").with(request -> Result.ok("title=" + request.getParameters().get("title").orElse("")));
        router.POST("/json").with(request -> {
            try (var body = request.getInputStream()) {
                return Result.ok("bytes=" + body.readAllBytes().length);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        server = new NinjaJetty(router, properties);
    }

    @AfterAll
    static void stopServer() {
        // close the client first: Jetty waits up to 1 s for idle keep-alive connections when it stops
        httpClient.close();
        server.stop();
    }

    @Test
    void multipartUploadWithinLimit_isAccepted() throws Exception {
        // given
        byte[] body = multipartBody(100);

        // when
        HttpResponse<String> response = post("/upload", "multipart/form-data; boundary=" + BOUNDARY,
                HttpRequest.BodyPublishers.ofByteArray(body));

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body().trim()).isEqualTo("files=1");
    }

    @Test
    void multipartUploadWithContentLengthAboveLimit_isRejectedWith413() throws Exception {
        // given
        byte[] body = multipartBody(MAX_UPLOAD_BYTES * 4);

        // when
        HttpResponse<String> response = post("/upload", "multipart/form-data; boundary=" + BOUNDARY,
                HttpRequest.BodyPublishers.ofByteArray(body));

        // then
        assertThat(response.statusCode()).isEqualTo(413);
    }

    @Test
    void chunkedMultipartUploadAboveLimit_isRejectedAsBadRequest() throws Exception {
        // given
        byte[] body = multipartBody(MAX_UPLOAD_BYTES * 4);
        // ofInputStream has an unknown length, so the client sends the body chunked without Content-Length
        var chunked = HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(body));

        // when
        HttpResponse<String> response = post("/upload", "multipart/form-data; boundary=" + BOUNDARY, chunked);

        // then
        // Without Content-Length the limit is only hit while Jetty parses the parts. Jetty reports that
        // as "400: bad multipart", which is passed on instead of turning it into a 500.
        assertThat(response.statusCode()).isEqualTo(400);
    }

    @Test
    void urlEncodedFormAboveLimit_isRejectedWith413() throws Exception {
        // given
        String body = "title=" + "a".repeat(MAX_UPLOAD_BYTES * 4);

        // when
        HttpResponse<String> response = post("/form", "application/x-www-form-urlencoded",
                HttpRequest.BodyPublishers.ofString(body));

        // then
        assertThat(response.statusCode()).isEqualTo(413);
    }

    @Test
    void chunkedJsonBodyAboveLimit_isRejectedWith413() throws Exception {
        // given a body without Content-Length, so only the limit while reading can catch it
        byte[] body = ("{\"text\":\"" + "a".repeat(MAX_UPLOAD_BYTES * 4) + "\"}").getBytes(StandardCharsets.UTF_8);
        var chunked = HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(body));

        // when
        HttpResponse<String> response = post("/json", "application/json", chunked);

        // then
        assertThat(response.statusCode()).isEqualTo(413);
    }

    @Test
    void chunkedJsonBodyWithinLimit_isReadCompletely() throws Exception {
        // given
        byte[] body = "{\"text\":\"hello\"}".getBytes(StandardCharsets.UTF_8);
        var chunked = HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(body));

        // when
        HttpResponse<String> response = post("/json", "application/json", chunked);

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("bytes=" + body.length);
    }

    @Test
    void filesOfAUrlEncodedForm_areEmpty() throws Exception {
        // when a controller asks for files of a request that is not multipart
        HttpResponse<String> response = post("/upload", "application/x-www-form-urlencoded",
                HttpRequest.BodyPublishers.ofString("title=hello"));

        // then
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("files=0");
    }

    private HttpResponse<String> post(String path, String contentType, HttpRequest.BodyPublisher body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path))
                .header("Content-Type", contentType)
                .timeout(Duration.ofSeconds(10))
                .POST(body)
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static byte[] multipartBody(int fileSize) {
        String head = "--" + BOUNDARY + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"a.bin\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n";
        String tail = "\r\n--" + BOUNDARY + "--\r\n";
        return (head + "x".repeat(fileSize) + tail).getBytes(StandardCharsets.ISO_8859_1);
    }
}
