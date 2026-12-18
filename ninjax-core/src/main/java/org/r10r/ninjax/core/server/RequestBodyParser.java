package org.r10r.ninjax.core.server;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;

/**
 * Reads the parameters of a JDK HttpServer request: the query string, plus the body if it is a form
 * (application/x-www-form-urlencoded or multipart/form-data). Other bodies (e.g. JSON) are left unread, the
 * controller reads them via Request.getInputStream().
 */
final class RequestBodyParser {

    // DELETE bodies are not parsed into parameters, but stay readable via the request input stream.
    private static final Set<String> METHODS_WITH_FORM_BODY = Set.of("POST", "PUT", "PATCH");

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
     * @throws PayloadTooLargeException if the body is larger than allowed
     */
    static ParsedBody parse(HttpExchange exchange, List<Path> tempFilesToDelete, long maxUploadBytes,
            long maxInMemoryBytes) throws IOException {

        Optional<Long> contentLength = contentLength(exchange);
        if (contentLength.isPresent() && contentLength.get() > maxUploadBytes) {
            throw new PayloadTooLargeException(
                    "Content-Length " + contentLength.get() + " exceeds maxUploadBytes=" + maxUploadBytes);
        }

        Map<String, List<String>> parameters = new LinkedHashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery != null) {
            parseUrlEncoded(rawQuery, StandardCharsets.UTF_8, parameters);
        }

        String contentType = Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Type")).orElse("");
        String mimeType = contentType.toLowerCase(Locale.ROOT);
        boolean isUrlEncodedForm = mimeType.startsWith("application/x-www-form-urlencoded");
        boolean isMultipartForm = mimeType.startsWith("multipart/form-data");

        if (!METHODS_WITH_FORM_BODY.contains(exchange.getRequestMethod().toUpperCase(Locale.ROOT))
                || !(isUrlEncodedForm || isMultipartForm)) {
            return new ParsedBody(parameters, Map.of(), false);
        }

        // also limits bodies without Content-Length (chunked)
        InputStream body = new LimitedInputStream(exchange.getRequestBody(), maxUploadBytes);

        if (isUrlEncodedForm) {
            Charset charset = charsetOf(contentType).orElse(StandardCharsets.UTF_8);
            parseUrlEncoded(new String(body.readAllBytes(), charset), charset, parameters);
            return new ParsedBody(parameters, Map.of(), true);
        }

        String boundary = boundaryOf(contentType)
                .orElseThrow(() -> new IOException("multipart/form-data missing boundary"));
        MultipartParser.Parts parts = MultipartParser.parse(body, boundary, tempFilesToDelete, maxInMemoryBytes);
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

    /**
     * @param contentType e.g. "text/plain; charset=ISO-8859-1"
     * @return the charset parameter, if present and known to the JVM
     */
    static Optional<Charset> charsetOf(String contentType) {
        return parameterOf(contentType, "charset").flatMap(name -> {
            try {
                return Optional.of(Charset.forName(name));
            } catch (IllegalArgumentException unknownCharset) {
                return Optional.empty();
            }
        });
    }

    private static Optional<String> boundaryOf(String contentType) {
        return parameterOf(contentType, "boundary").filter(boundary -> !boundary.isBlank());
    }

    /**
     * @return the value of a Content-Type parameter like "charset=utf-8", without quotes
     */
    private static Optional<String> parameterOf(String contentType, String parameterName) {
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

    private static Optional<Long> contentLength(HttpExchange exchange) {
        try {
            return Optional.ofNullable(exchange.getRequestHeaders().getFirst("Content-Length"))
                    .map(value -> Long.parseLong(value.trim()));
        } catch (NumberFormatException invalidHeader) {
            return Optional.empty();
        }
    }

    /**
     * Adds the parameters of "a=1&b=2&a=3" to parameters. A pair without "=" gets an empty value.
     */
    private static void parseUrlEncoded(String urlEncoded, Charset charset, Map<String, List<String>> parameters) {
        if (urlEncoded.isBlank()) {
            return;
        }
        for (String pair : urlEncoded.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            parameters.computeIfAbsent(urlDecode(name, charset), key -> new ArrayList<>()).add(urlDecode(value, charset));
        }
    }

    private static String urlDecode(String urlEncoded, Charset charset) {
        try {
            return URLDecoder.decode(urlEncoded, charset);
        } catch (IllegalArgumentException invalidEncoding) {
            return urlEncoded; // e.g. "100%" is passed on as it is
        }
    }
}
