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
package org.r10r.ninjax.core;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * An HTTP request as controllers and filters see it. Immutable: filters that want to change it
 * create a modified copy with {@link #toBuilder()}.
 */
public final class Request {

    private final String httpMethod;
    private final String requestPath;
    private final InputStreamGetter inputStreamGetter;
    private final FileItemsGetter fileItemsGetter;
    private final List<NinjaCookie> ninjaCookies;
    private final Headers headers;
    private final Parameters parameters;
    private final Optional<NinjaSession> ninjaSession;
    private final Locale locale;
    private final Map<String, String> pathParameters;
    private final String remoteAddress;

    /**
     * Gives access to the request body. The servers read it lazily, only if a controller asks for it.
     */
    @FunctionalInterface
    public interface InputStreamGetter {
        InputStream get();
    }

    /**
     * Gives access to the files of a multipart upload.
     */
    @FunctionalInterface
    public interface FileItemsGetter {
        List<FileItem> getFileItems(String fieldName);
    }

    /**
     * Constructor enforcing non-null values and defensive copies. Usually you use {@link #builder()}.
     */
    public Request(
            String httpMethod,
            String requestPath,
            InputStreamGetter inputStreamGetter,
            FileItemsGetter fileItemsGetter,
            List<NinjaCookie> ninjaCookies,
            Headers headers,
            Parameters parameters,
            Optional<NinjaSession> ninjaSession,
            Locale locale,
            Map<String, String> pathParameters,
            String remoteAddress
    ) {
        this.httpMethod = Objects.requireNonNull(httpMethod, "httpMethod must not be null");
        this.requestPath = Objects.requireNonNull(requestPath, "requestPath must not be null");
        this.inputStreamGetter = Objects.requireNonNull(inputStreamGetter, "inputStreamGetter must not be null");
        this.fileItemsGetter = Objects.requireNonNull(fileItemsGetter, "fileItemsGetter must not be null");
        this.ninjaCookies = List.copyOf(Objects.requireNonNull(ninjaCookies, "ninjaCookies must not be null"));
        this.headers = Objects.requireNonNull(headers, "headers must not be null");
        this.parameters = Objects.requireNonNull(parameters, "parameters must not be null");
        this.ninjaSession = Objects.requireNonNull(ninjaSession, "ninjaSession must not be null");
        this.locale = Objects.requireNonNull(locale, "locale must not be null");
        this.pathParameters = Map.copyOf(Objects.requireNonNull(pathParameters, "pathParameters must not be null"));
        this.remoteAddress = Objects.requireNonNull(remoteAddress, "remoteAddress must not be null");
    }

    // ---- getters (get... style) ----

    /**
     * The HTTP method as sent by the client, e.g. "GET" or "POST". A HEAD request answered by a GET route
     * still says "HEAD".
     */
    public String getHttpMethod() {
        return httpMethod;
    }

    /**
     * The raw request path as sent by the client, still percent-encoded (e.g. "/files/my%20file.txt").
     * Routes are matched against this raw path. Use {@link #getPathParameter(String)} for decoded values.
     */
    public String getRequestPath() {
        return requestPath;
    }

    /**
     * The request body. For urlencoded and multipart forms the server already consumed the body
     * (see {@link #getParameters()} and {@link #getFiles(String)}), then this stream is empty.
     * The servers enforce ninja.http.maxUploadBytes while it is read.
     */
    public InputStream getInputStream() {
        return inputStreamGetter.get();
    }

    public List<NinjaCookie> getNinjaCookies() {
        return ninjaCookies;
    }

    public Headers getHeaders() {
        return headers;
    }

    /**
     * Query parameters, plus form parameters of urlencoded and multipart bodies.
     */
    public Parameters getParameters() {
        return parameters;
    }

    public Optional<NinjaSession> getNinjaSession() {
        return ninjaSession;
    }

    public Locale getLocale() {
        return locale;
    }

    /**
     * The raw (still percent-encoded) path parameters. Usually you want {@link #getPathParameter(String)}.
     */
    public Map<String, String> getPathParameters() {
        return pathParameters;
    }

    /**
     * The IP address of the client, e.g. "203.0.113.7" or "2001:db8:0:0:0:0:0:1" (IPv6 without brackets).
     *
     * Behind a reverse proxy or load balancer this is the address of the proxy. The X-Forwarded-For header is not
     * used, because every client can send it with any value. If your proxy sets it, read it yourself with
     * {@code getHeaders().get("X-Forwarded-For")} and trust only the part your proxy added.
     */
    public String getRemoteAddress() {
        return remoteAddress;
    }

    /**
     * Content of this path parameter, percent-decoded exactly once.
     *
     * For instance "my%20name" becomes "my name". A "+" stays a "+" (only query strings
     * and forms use "+" for spaces). Returns empty if the parameter does not exist or
     * is not validly encoded (e.g. "100%").
     */
    public Optional<String> getPathParameter(String pathParameterName) {
        return Optional.ofNullable(pathParameters.get(pathParameterName))
                .flatMap(Request::decodePath);
    }

    /**
     * Percent-decodes a raw (still encoded) URL path or path segment.
     *
     * @return the decoded path, or empty if the encoding is invalid
     */
    static Optional<String> decodePath(String rawPath) {
        try {
            // URLDecoder implements form decoding, which turns "+" into a space. Protect it first.
            return Optional.of(URLDecoder.decode(rawPath.replace("+", "%2B"), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException invalidEncoding) {
            return Optional.empty();
        }
    }

    /**
     * All files uploaded for this field name of a multipart form.
     */
    public List<FileItem> getFiles(String fieldName) {
        return fileItemsGetter.getFileItems(fieldName);
    }

    /**
     * The first file uploaded for this field name (if any).
     */
    public Optional<FileItem> getFile(String fieldName) {
        return getFiles(fieldName).stream().findFirst();
    }

    // ---- Builder ----

    /**
     * A builder with defaults for everything: a GET request to "/" from 127.0.0.1 without body, headers,
     * parameters, cookies or session. Handy in tests: set only what matters.
     */
    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        Builder builder = new Builder()
                .httpMethod(this.httpMethod)
                .requestPath(this.requestPath)
                .inputStreamGetter(this.inputStreamGetter)
                .fileItemsGetter(this.fileItemsGetter)
                .ninjaCookies(this.ninjaCookies)
                .headers(this.headers)
                .parameters(this.parameters)
                .locale(this.locale)
                .pathParameters(this.pathParameters)
                .remoteAddress(this.remoteAddress);
        builder.ninjaSession = this.ninjaSession;
        return builder;
    }

    public static final class Builder {

        private String httpMethod = "GET";
        private String requestPath = "/";
        private InputStreamGetter inputStreamGetter = InputStream::nullInputStream;
        private FileItemsGetter fileItemsGetter = fieldName -> List.of();
        private List<NinjaCookie> ninjaCookies = List.of();
        private Headers headers = new Headers();
        private Parameters parameters = new Parameters();
        private Optional<NinjaSession> ninjaSession = Optional.empty();
        private Locale locale = Locale.getDefault();
        private Map<String, String> pathParameters = Map.of();
        private String remoteAddress = "127.0.0.1";

        private Builder() {
        }

        public Builder httpMethod(String httpMethod) {
            this.httpMethod = httpMethod;
            return this;
        }

        public Builder requestPath(String requestPath) {
            this.requestPath = requestPath;
            return this;
        }

        public Builder inputStreamGetter(InputStreamGetter inputStreamGetter) {
            this.inputStreamGetter = inputStreamGetter;
            return this;
        }

        public Builder fileItemsGetter(FileItemsGetter fileItemsGetter) {
            this.fileItemsGetter = fileItemsGetter;
            return this;
        }

        public Builder ninjaCookies(List<NinjaCookie> ninjaCookies) {
            this.ninjaCookies = ninjaCookies;
            return this;
        }

        public Builder headers(Headers headers) {
            this.headers = headers;
            return this;
        }

        public Builder parameters(Parameters parameters) {
            this.parameters = parameters;
            return this;
        }

        public Builder ninjaSession(NinjaSession ninjaSession) {
            this.ninjaSession = Optional.of(ninjaSession);
            return this;
        }

        public Builder withoutNinjaSession() {
            this.ninjaSession = Optional.empty();
            return this;
        }

        public Builder locale(Locale locale) {
            this.locale = locale;
            return this;
        }

        public Builder pathParameters(Map<String, String> pathParameters) {
            this.pathParameters = pathParameters;
            return this;
        }

        public Builder remoteAddress(String remoteAddress) {
            this.remoteAddress = remoteAddress;
            return this;
        }

        public Request build() {
            return new Request(
                    httpMethod,
                    requestPath,
                    inputStreamGetter,
                    fileItemsGetter,
                    ninjaCookies,
                    headers,
                    parameters,
                    ninjaSession,
                    locale,
                    pathParameters,
                    remoteAddress
            );
        }
    }

    // ---- Nested value types ----

    /**
     * Query and form parameters. A parameter can have several values ("?tag=a&amp;tag=b").
     */
    public static final class Parameters {

        private final Map<String, List<String>> parameters;

        public Parameters() {
            this(Map.of());
        }

        public Parameters(Map<String, List<String>> parameters) {
            Objects.requireNonNull(parameters, "parameters must not be null");
            Map<String, List<String>> copy = new TreeMap<>();
            parameters.forEach((name, values) -> copy.put(name, List.copyOf(values)));
            this.parameters = Collections.unmodifiableMap(copy);
        }

        /**
         * @return the first value of this parameter
         */
        public Optional<String> get(String parameterName) {
            return getAll(parameterName).stream().findFirst();
        }

        /**
         * @return the first value of this parameter as int, empty if it is missing or no whole number in int range
         */
        public Optional<Integer> getInt(String parameterName) {
            return get(parameterName).flatMap(value -> parseNumber(value, Integer::valueOf));
        }

        /**
         * @return the first value of this parameter as long, empty if it is missing or no whole number in long range
         */
        public Optional<Long> getLong(String parameterName) {
            return get(parameterName).flatMap(value -> parseNumber(value, Long::valueOf));
        }

        private static <T> Optional<T> parseNumber(String value, Function<String, T> parser) {
            try {
                return Optional.of(parser.apply(value.strip()));
            } catch (NumberFormatException notANumber) {
                return Optional.empty();
            }
        }

        public List<String> getAll(String parameterName) {
            return parameters.getOrDefault(parameterName, List.of());
        }

        /**
         * @return all parameters, sorted by name. Immutable, like the lists in it.
         */
        public Map<String, List<String>> getParameters() {
            return parameters;
        }
    }

    /**
     * HTTP header names are case-insensitive (RFC 9110), so all lookups ignore case.
     * This matters because servers pass names differently: Jetty keeps them as sent by the
     * client ("Content-Type"), the JDK HttpServer normalizes them ("Content-type").
     */
    public static final class Headers {

        private final Map<String, List<String>> headers;

        public Headers() {
            this(Map.of());
        }

        public Headers(Map<String, List<String>> headers) {
            Objects.requireNonNull(headers, "headers must not be null");
            Map<String, List<String>> caseInsensitiveMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            headers.forEach((name, values) -> caseInsensitiveMap.merge(name, List.copyOf(values),
                    (existing, additional) -> Stream.concat(existing.stream(), additional.stream()).toList()));
            this.headers = Collections.unmodifiableMap(caseInsensitiveMap);
        }

        public Optional<String> get(String headerNameCaseInsensitive) {
            var list = headers.get(headerNameCaseInsensitive);
            return (list == null || list.isEmpty()) ? Optional.empty() : Optional.of(list.get(0));
        }

        public List<String> getAll(String headerNameCaseInsensitive) {
            return headers.getOrDefault(headerNameCaseInsensitive, List.of());
        }

        public Map<String, List<String>> getHeaders() {
            return headers;
        }
    }
}
