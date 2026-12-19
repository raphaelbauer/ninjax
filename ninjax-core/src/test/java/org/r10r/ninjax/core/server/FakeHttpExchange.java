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

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;

/**
 * Minimal HttpExchange for unit tests.
 */
final class FakeHttpExchange extends HttpExchange {

    private final Headers requestHeaders = new Headers();
    private final Headers responseHeaders = new Headers();
    private final URI uri;
    private final String method;
    private final InputStream requestBody;
    private final ByteArrayOutputStream responseBody = new ByteArrayOutputStream();
    private int responseCode = -1;
    private long responseLength;

    private FakeHttpExchange(String method, URI uri, Headers headers, InputStream requestBody) {
        this.method = method;
        this.uri = uri;
        this.requestHeaders.putAll(headers);
        this.requestBody = requestBody;
    }

    static Builder builder() {
        return new Builder();
    }

    static final class Builder {

        private String method = "GET";
        private URI uri = URI.create("http://localhost/");
        private final Headers headers = new Headers();
        private InputStream body = InputStream.nullInputStream();

        Builder method(String m) {
            this.method = m;
            return this;
        }

        Builder uri(String u) {
            this.uri = URI.create(u);
            return this;
        }

        Builder header(String k, String v) {
            this.headers.add(k, v);
            return this;
        }

        Builder bodyBytes(byte[] b) {
            this.body = new ByteArrayInputStream(b == null ? new byte[0] : b);
            return this;
        }

        Builder body(InputStream in) {
            this.body = in;
            return this;
        }

        FakeHttpExchange build() {
            return new FakeHttpExchange(method, uri, headers, body);
        }
    }

    @Override
    public Headers getRequestHeaders() {
        return requestHeaders;
    }

    @Override
    public Headers getResponseHeaders() {
        return responseHeaders;
    }

    @Override
    public URI getRequestURI() {
        return uri;
    }

    @Override
    public String getRequestMethod() {
        return method;
    }

    @Override
    public HttpContext getHttpContext() {
        return null;
    }

    @Override
    public void close() {
        /* no-op */ }

    @Override
    public InputStream getRequestBody() {
        return requestBody;
    }

    @Override
    public OutputStream getResponseBody() {
        return responseBody;
    }

    @Override
    public void sendResponseHeaders(int rCode, long responseLength) {
        this.responseCode = rCode;
        this.responseLength = responseLength;
    }

    /**
     * @return the length passed to sendResponseHeaders
     */
    long responseLength() {
        return responseLength;
    }

    byte[] responseBodyBytes() {
        return responseBody.toByteArray();
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
        return new InetSocketAddress("127.0.0.1", 12345);
    }

    @Override
    public int getResponseCode() {
        return responseCode;
    }

    @Override
    public InetSocketAddress getLocalAddress() {
        return new InetSocketAddress("127.0.0.1", 8080);
    }

    @Override
    public String getProtocol() {
        return "HTTP/1.1";
    }

    @Override
    public Object getAttribute(String name) {
        return null;
    }

    @Override
    public void setAttribute(String name, Object value) {
    }

    @Override
    public void setStreams(InputStream i, OutputStream o) {
    }

    @Override
    public HttpPrincipal getPrincipal() {
        return null;
    }
}
