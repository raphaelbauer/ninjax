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

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.r10r.ninjax.core.PayloadTooLargeException;

/**
 * Parses query strings and application/x-www-form-urlencoded bodies. Both servers use it, so they parse forms
 * the same way and with the same limits.
 *
 * Every call accepts at most maxFields name/value pairs and fails right after that, before it decodes the rest.
 * Without such a limit a 10 MiB body like "a&amp;a&amp;a&amp;..." becomes millions of parameters.
 */
public final class FormParser {

    // DELETE bodies are not parsed into parameters, but stay readable via the request input stream.
    private static final Set<String> METHODS_WITH_FORM_BODY = Set.of("POST", "PUT", "PATCH");

    private FormParser() {
    }

    /**
     * @return true for POST, PUT and PATCH: the methods whose form bodies are parsed into parameters
     */
    public static boolean isFormMethod(String httpMethod) {
        return METHODS_WITH_FORM_BODY.contains(httpMethod.toUpperCase(Locale.ROOT));
    }

    /**
     * @param contentType the Content-Type header, "" if there is none
     */
    public static boolean isUrlEncodedForm(String contentType) {
        return contentType.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded");
    }

    /**
     * Reads the whole body and adds its parameters. The charset comes from the Content-Type, UTF-8 by default.
     *
     * @param body the request body. Limit its size before (e.g. with a LimitedInputStream).
     * @throws PayloadTooLargeException if the body has more than maxFields pairs
     */
    public static void parseUrlEncodedBody(InputStream body, String contentType,
            Map<String, List<String>> parameters, int maxFields) throws IOException {
        Charset charset = charsetOf(contentType).orElse(StandardCharsets.UTF_8);
        parseUrlEncoded(new String(body.readAllBytes(), charset), charset, parameters, maxFields);
    }

    /**
     * Adds the parameters of "a=1&amp;b=2&amp;a=3" to parameters. A pair without "=" gets an empty value. Invalid
     * percent encodings (e.g. "100%") are passed on as they are.
     *
     * @throws PayloadTooLargeException if there are more than maxFields pairs
     */
    public static void parseUrlEncoded(String urlEncoded, Charset charset, Map<String, List<String>> parameters,
            int maxFields) throws PayloadTooLargeException {
        if (urlEncoded.isBlank()) {
            return;
        }
        // indexOf instead of split("&"), so a huge body fails after maxFields pairs instead of being split first
        int fields = 0;
        int start = 0;
        while (start <= urlEncoded.length()) {
            int end = urlEncoded.indexOf('&', start);
            if (end < 0) {
                end = urlEncoded.length();
            }
            if (end > start) {
                fields++;
                if (fields > maxFields) {
                    throw new PayloadTooLargeException(
                            "More than " + maxFields + " form fields (ninja.http.maxFormFields)");
                }
                String pair = urlEncoded.substring(start, end);
                int eq = pair.indexOf('=');
                String name = eq >= 0 ? pair.substring(0, eq) : pair;
                String value = eq >= 0 ? pair.substring(eq + 1) : "";
                parameters.computeIfAbsent(urlDecode(name, charset), key -> new ArrayList<>())
                        .add(urlDecode(value, charset));
            }
            start = end + 1;
        }
    }

    /**
     * @param contentType e.g. "text/plain; charset=ISO-8859-1"
     * @return the charset parameter, if present and known to the JVM
     */
    public static Optional<Charset> charsetOf(String contentType) {
        return contentTypeParameter(contentType, "charset").flatMap(name -> {
            try {
                return Optional.of(Charset.forName(name));
            } catch (IllegalArgumentException unknownCharset) {
                return Optional.empty();
            }
        });
    }

    /**
     * @return the value of a Content-Type parameter like "charset=utf-8", without quotes
     */
    static Optional<String> contentTypeParameter(String contentType, String parameterName) {
        String prefix = parameterName + "=";
        for (String parameter : contentType.split(";")) {
            String trimmed = parameter.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                String value = trimmed.substring(prefix.length()).trim();
                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1);
                }
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private static String urlDecode(String urlEncoded, Charset charset) {
        try {
            return URLDecoder.decode(urlEncoded, charset);
        } catch (IllegalArgumentException invalidEncoding) {
            return urlEncoded; // e.g. "100%" is passed on as it is
        }
    }
}
