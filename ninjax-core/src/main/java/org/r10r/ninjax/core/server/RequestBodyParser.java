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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;

/**
 * Reads the parameters of a JDK HttpServer request: the query string, plus the body if it is a form
 * (application/x-www-form-urlencoded or multipart/form-data). Other bodies (e.g. JSON) are left unread, the
 * controller reads them via Request.getInputStream().
 */
final class RequestBodyParser {

    private RequestBodyParser() {
    }

    /**
     * @param parameters query parameters first, then form parameters
     * @param filesByField the uploaded files by field name
     * @param bodyAlreadyConsumed true if the body was read as a form
     */
    record ParsedBody(
            Map<String, List<String>> parameters,
            Map<String, List<MultipartParser.MultipartFile>> filesByField,
            boolean bodyAlreadyConsumed) {

        List<MultipartParser.MultipartFile> files(String fieldName) {
            return filesByField.getOrDefault(fieldName, List.of());
        }
    }

    /**
     * Parses query parameters plus form parameters and files.
     *
     * @param tempFilesToDelete gets every temp file created for an uploaded file. The caller deletes them after
     *        the request.
     * @param maxUploadBytes max size of the whole body
     * @param maxInMemoryBytes max size of a multipart text field
     * @param maxFormFields max number of pairs in the query string and in a urlencoded body, max number of parts
     *        of a multipart body
     * @throws PayloadTooLargeException if the body is larger than allowed or has too many fields
     */
    static ParsedBody parse(HttpExchange exchange, List<Path> tempFilesToDelete, long maxUploadBytes,
            long maxInMemoryBytes, int maxFormFields) throws IOException {

        Optional<Long> contentLength = contentLength(exchange);
        if (contentLength.isPresent() && contentLength.get() > maxUploadBytes) {
            throw new PayloadTooLargeException(
                    "Content-Length " + contentLength.get() + " exceeds maxUploadBytes=" + maxUploadBytes);
        }

        Map<String, List<String>> parameters = new LinkedHashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery != null) {
            FormParser.parseUrlEncoded(rawQuery, StandardCharsets.UTF_8, parameters, maxFormFields);
        }

        String contentType = Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Type")).orElse("");
        boolean isUrlEncodedForm = FormParser.isUrlEncodedForm(contentType);
        boolean isMultipartForm = contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data");

        if (!FormParser.isFormMethod(exchange.getRequestMethod()) || !(isUrlEncodedForm || isMultipartForm)) {
            return new ParsedBody(parameters, Map.of(), false);
        }

        // also limits bodies without Content-Length (chunked)
        InputStream body = new LimitedInputStream(exchange.getRequestBody(), maxUploadBytes);

        if (isUrlEncodedForm) {
            FormParser.parseUrlEncodedBody(body, contentType, parameters, maxFormFields);
            return new ParsedBody(parameters, Map.of(), true);
        }

        String boundary = FormParser.contentTypeParameter(contentType, "boundary")
                .filter(value -> !value.isBlank())
                .orElseThrow(() -> new IOException("multipart/form-data missing boundary"));
        MultipartParser.Parts parts = MultipartParser.parse(
                body, boundary, tempFilesToDelete, maxInMemoryBytes, maxFormFields);
        parts.fields().forEach((name, values) ->
                parameters.computeIfAbsent(name, key -> new ArrayList<>()).addAll(values));
        return new ParsedBody(parameters, parts.filesByField(), true);
    }

    /**
     * The request body for the controller. Empty if the body was already read as a form. Otherwise the raw body,
     * limited to maxUploadBytes: the controller reads it lazily, so the limit must be enforced while reading.
     *
     * Every call to get() returns the SAME limited stream. A new wrapper per call would reset the byte counter and
     * allow reading past the limit by calling get() again.
     */
    static Request.InputStreamGetter inputStreamGetter(HttpExchange exchange, ParsedBody parsedBody,
            long maxUploadBytes) {
        if (parsedBody.bodyAlreadyConsumed()) {
            return InputStream::nullInputStream;
        }
        InputStream limitedBody = new LimitedInputStream(exchange.getRequestBody(), maxUploadBytes);
        return () -> limitedBody;
    }

    private static Optional<Long> contentLength(HttpExchange exchange) {
        try {
            return Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Length"))
                    .map(value -> Long.parseLong(value.trim()));
        } catch (NumberFormatException invalidHeader) {
            return Optional.empty();
        }
    }
}
