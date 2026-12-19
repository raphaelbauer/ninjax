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
package org.r10r.ninjax.test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;

/**
 * Builds test requests for a route, including its path parameters.
 *
 * Example usage:
 * <pre>
 * Request request = TestRequestBuilder
 *     .create("POST", "/tasks/{id}")
 *     .requestPath("/tasks/42")
 *     .parameter("title", "Buy milk")
 *     .header("Accept-Language", "de")
 *     .build();
 * </pre>
 */
public class TestRequestBuilder {

    private final String httpMethod;
    private final String routePath;
    private String requestPath;
    private final Map<String, List<String>> parameters = new LinkedHashMap<>();
    private final Map<String, List<String>> headers = new LinkedHashMap<>();
    private String body = "";
    private Locale locale = Locale.ENGLISH;
    private Optional<NinjaSession> ninjaSession = Optional.empty();
    private final List<NinjaCookie> ninjaCookies = new ArrayList<>();
    private String remoteAddress = "127.0.0.1";

    private TestRequestBuilder(String httpMethod, String routePath) {
        this.httpMethod = Objects.requireNonNull(httpMethod, "httpMethod");
        this.routePath = Objects.requireNonNull(routePath, "routePath");
        this.requestPath = routePath;
    }

    /**
     * @param httpMethod The HTTP method (e.g., "GET", "POST")
     * @param routePath  The route path as registered in the router (e.g., "/tasks/{id}")
     */
    public static TestRequestBuilder create(String httpMethod, String routePath) {
        return new TestRequestBuilder(httpMethod, routePath);
    }

    /**
     * The actual request path, if it differs from the route path (e.g. "/tasks/42" for "/tasks/{id}").
     */
    public TestRequestBuilder requestPath(String requestPath) {
        this.requestPath = Objects.requireNonNull(requestPath, "requestPath");
        return this;
    }

    /**
     * Adds a form or query parameter with one or more values.
     */
    public TestRequestBuilder parameter(String name, String... values) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(values, "values");
        parameters.computeIfAbsent(name, k -> new ArrayList<>()).addAll(List.of(values));
        return this;
    }

    public TestRequestBuilder header(String name, String value) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");
        headers.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
        return this;
    }

    public TestRequestBuilder headers(Map<String, List<String>> headers) {
        Objects.requireNonNull(headers, "headers");
        headers.forEach((name, values) -> values.forEach(value -> header(name, value)));
        return this;
    }

    /**
     * The request body (UTF-8).
     */
    public TestRequestBuilder body(String body) {
        this.body = Objects.requireNonNull(body, "body");
        return this;
    }

    public TestRequestBuilder locale(Locale locale) {
        this.locale = Objects.requireNonNull(locale, "locale");
        return this;
    }

    public TestRequestBuilder session(NinjaSession ninjaSession) {
        this.ninjaSession = Optional.of(Objects.requireNonNull(ninjaSession, "ninjaSession"));
        return this;
    }

    public TestRequestBuilder cookie(NinjaCookie cookie) {
        this.ninjaCookies.add(Objects.requireNonNull(cookie, "cookie"));
        return this;
    }

    public TestRequestBuilder remoteAddress(String remoteAddress) {
        this.remoteAddress = Objects.requireNonNull(remoteAddress, "remoteAddress");
        return this;
    }

    /**
     * @throws IllegalArgumentException if the request path does not match the route path
     */
    public Request build() {
        Map<String, String> pathParameters = new Router.Route(httpMethod, routePath, request -> Result.ok(), List.of())
                .match(requestPath)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Request path '" + requestPath + "' does not match route '" + routePath + "'"));

        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        Request.Builder builder = Request.builder()
                .httpMethod(httpMethod)
                .requestPath(requestPath)
                .pathParameters(pathParameters)
                .inputStreamGetter(() -> new ByteArrayInputStream(bodyBytes))
                .ninjaCookies(ninjaCookies)
                .headers(new Request.Headers(headers))
                .parameters(new Request.Parameters(parameters))
                .locale(locale)
                .remoteAddress(remoteAddress);
        ninjaSession.ifPresent(builder::ninjaSession);
        return builder.build();
    }
}
