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

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.List;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Request;

/**
 * A request of the JDK HttpServer, as the NinjaRequestHandler sees it.
 */
final class JdkServerRequest implements ServerRequest {

    private final HttpExchange exchange;
    private final List<Path> tempFilesToDelete;
    private final ServerSettings settings;

    /**
     * @param tempFilesToDelete gets the temp files of uploaded files. The caller deletes them after the request.
     */
    JdkServerRequest(HttpExchange exchange, List<Path> tempFilesToDelete, ServerSettings settings) {
        this.exchange = exchange;
        this.tempFilesToDelete = tempFilesToDelete;
        this.settings = settings;
    }

    @Override
    public String httpMethod() {
        return exchange.getRequestMethod();
    }

    @Override
    public String rawPath() {
        // The raw (still encoded) path, like Jetty. Decoding it here as well led to double decoding ("%2525" -> "%").
        return exchange.getRequestURI().getRawPath();
    }

    @Override
    public Request.Headers headers() {
        return new Request.Headers(exchange.getRequestHeaders());
    }

    @Override
    public List<NinjaCookie> cookies() {
        return CookieHeaders.parse(exchange.getRequestHeaders().getOrDefault("Cookie", List.of()));
    }

    @Override
    public String remoteAddress() {
        InetSocketAddress remote = exchange.getRemoteAddress();
        return remote.getAddress() != null ? remote.getAddress().getHostAddress() : remote.getHostString();
    }

    @Override
    public Body readBody() throws IOException {
        RequestBodyParser.ParsedBody parsedBody = RequestBodyParser.parse(
                exchange, tempFilesToDelete, settings.maxUploadBytes(), settings.maxInMemoryBytes(),
                settings.maxFormFields());
        return new Body(
                parsedBody.parameters(),
                RequestBodyParser.inputStreamGetter(exchange, parsedBody, settings.maxUploadBytes()),
                fieldName -> parsedBody.files(fieldName).stream()
                        .map(MultipartParser.MultipartFile::toFileItem)
                        .toList());
    }
}
