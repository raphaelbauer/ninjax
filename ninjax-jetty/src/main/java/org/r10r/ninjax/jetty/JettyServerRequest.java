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

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.r10r.ninjax.core.FileItem;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.server.FormParser;
import org.r10r.ninjax.core.server.LimitedInputStream;
import org.r10r.ninjax.core.server.ServerRequest;
import org.r10r.ninjax.core.server.ServerSettings;
import org.r10r.ninjax.jetty.NinjaJetty.NinjaJettyHelper;

/**
 * A request of Jetty, as the NinjaRequestHandler sees it.
 */
final class JettyServerRequest implements ServerRequest {

    private final HttpServletRequest httpServletRequest;
    private final long maxUploadBytes;
    private final int maxFormFields;

    // created on first use, then the same stream for every call, so its byte count is never reset
    private Optional<InputStream> limitedBody = Optional.empty();

    JettyServerRequest(HttpServletRequest httpServletRequest, ServerSettings settings) {
        this.httpServletRequest = httpServletRequest;
        this.maxUploadBytes = settings.maxUploadBytes();
        this.maxFormFields = settings.maxFormFields();
    }

    @Override
    public String httpMethod() {
        return httpServletRequest.getMethod();
    }

    @Override
    public String rawPath() {
        return httpServletRequest.getRequestURI();
    }

    @Override
    public Request.Headers headers() {
        return NinjaJettyHelper.extractHeaders(httpServletRequest);
    }

    @Override
    public String remoteAddress() {
        return withoutBrackets(httpServletRequest.getRemoteAddr());
    }

    /**
     * Jetty writes IPv6 addresses in brackets ("[0:0:0:0:0:0:0:1]"), the JDK server does not.
     */
    static String withoutBrackets(String address) {
        return address.startsWith("[") && address.endsWith("]") ? address.substring(1, address.length() - 1) : address;
    }

    @Override
    public List<NinjaCookie> cookies() {
        if (httpServletRequest.getCookies() == null) {
            return List.of();
        }
        return Arrays.stream(httpServletRequest.getCookies())
                .map(NinjaJettyHelper::convertServletCookieToNinjaCookie)
                .toList();
    }

    @Override
    public Body readBody() throws IOException {
        if (httpServletRequest.getContentLengthLong() > maxUploadBytes) {
            throw new PayloadTooLargeException("Content-Length " + httpServletRequest.getContentLengthLong()
                    + " exceeds maxUploadBytes=" + maxUploadBytes);
        }
        if (isMultipart()) {
            // Must be set before the parameters are read. Without explicit limits Jetty accepts uploads of any
            // size, which lets a client fill up the temp directory. These limits also cover chunked uploads that
            // don't send a Content-Length. The number of parts is limited by the context's maxFormKeys.
            httpServletRequest.setAttribute("org.eclipse.jetty.multipartConfig", new MultipartConfigElement(
                    System.getProperty("java.io.tmpdir"), maxUploadBytes, maxUploadBytes, 0));
            return new Body(
                    NinjaJettyHelper.toParameters(httpServletRequest.getParameterMap()),
                    this::limitedBody,
                    this::files);
        }

        // Query strings and urlencoded bodies are parsed by the FormParser of ninjax-core, exactly like on the JDK
        // server. Jetty's own form parser (getParameterMap) gets quadratically slower with repeated keys: a few
        // MiB of "a=1&a=1&..." keep a thread busy for minutes.
        Map<String, List<String>> parameters = new LinkedHashMap<>();
        String rawQuery = httpServletRequest.getQueryString();
        if (rawQuery != null) {
            FormParser.parseUrlEncoded(rawQuery, StandardCharsets.UTF_8, parameters, maxFormFields);
        }
        String contentType = Optional.ofNullable(httpServletRequest.getContentType()).orElse("");
        if (FormParser.isFormMethod(httpMethod()) && FormParser.isUrlEncodedForm(contentType)) {
            FormParser.parseUrlEncodedBody(limitedBody(), contentType, parameters, maxFormFields);
            return new Body(parameters, InputStream::nullInputStream, this::files);
        }
        return new Body(parameters, this::limitedBody, this::files);
    }

    private boolean isMultipart() {
        String contentType = httpServletRequest.getContentType();
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    private InputStream limitedBody() {
        if (limitedBody.isEmpty()) {
            try {
                limitedBody = Optional.of(new LimitedInputStream(httpServletRequest.getInputStream(), maxUploadBytes));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return limitedBody.get();
    }

    private List<FileItem> files(String fieldName) {
        if (!isMultipart()) {
            return List.of();
        }
        try {
            List<FileItem> files = new ArrayList<>();
            for (Part part : httpServletRequest.getParts()) {
                if (part.getName().equals(fieldName)) {
                    files.add(new FileItem(
                            part.getSubmittedFileName(), part.getContentType(), part.getSize(), part.getInputStream()));
                }
            }
            return files;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (ServletException e) {
            throw new IllegalStateException("Could not read the uploaded files", e);
        }
    }
}
