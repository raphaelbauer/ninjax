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

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.r10r.ninjax.core.FileItem;
import org.r10r.ninjax.core.PayloadTooLargeException;

/**
 * Binary-safe multipart/form-data parser (RFC 7578) for the JDK HttpServer. It scans the bytes for the boundary
 * instead of reading lines, so file content can contain anything.
 *
 * <ul>
 * <li>File parts always go to temp files. The caller deletes them after the request.</li>
 * <li>Text fields are kept in memory (they become String parameters anyway), up to maxInMemoryBytes each.</li>
 * <li>Exactly one trailing CRLF (or LF) is stripped from a text field value.</li>
 * <li>At most maxParts parts (text fields and files together). Without that limit a 10 MiB body of empty file
 * parts would create about 150,000 temp files.</li>
 * </ul>
 */
final class MultipartParser {

    // RFC 2046 limits boundaries to 70 characters. Enforcing it keeps the boundary search cheap: its worst case
    // grows with the boundary length.
    private static final int MAX_BOUNDARY_LENGTH = 70;

    private MultipartParser() {
    }

    /**
     * @param fields the text fields by name
     * @param filesByField the uploaded files by field name
     */
    record Parts(Map<String, List<String>> fields, Map<String, List<MultipartFile>> filesByField) {
    }

    /**
     * An uploaded file, stored in a temp file until the request is done.
     *
     * @param submittedFileName the file name the client sent
     * @param contentType the content type of the part, if the client sent one
     */
    record MultipartFile(String fieldName, String submittedFileName, Optional<String> contentType, long size,
            Path tempFile) {

        FileItem toFileItem() {
            try {
                return new FileItem(submittedFileName, contentType.orElse(null), size, Files.newInputStream(tempFile));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /**
     * Parses the body. Every temp file created is added to tempFilesToDelete right away, also when parsing fails
     * halfway through.
     *
     * @throws PayloadTooLargeException if a text field is larger than maxInMemoryBytes or the body has more than
     *         maxParts parts
     */
    static Parts parse(InputStream body, String boundary, List<Path> tempFilesToDelete, long maxInMemoryBytes,
            int maxParts) throws IOException {

        if (boundary.length() > MAX_BOUNDARY_LENGTH) {
            throw new IOException("multipart boundary longer than " + MAX_BOUNDARY_LENGTH + " characters");
        }

        byte[] delimiter = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        MultipartInput in = new MultipartInput(body);
        Parts parts = new Parts(new LinkedHashMap<>(), new LinkedHashMap<>());

        // skip the preamble up to the first delimiter
        if (!in.copyUntil(delimiter, OutputStream.nullOutputStream()) || isFinalDelimiter(in)) {
            return parts;
        }

        boolean done = false;
        int partCount = 0;
        while (!done) {
            partCount++;
            if (partCount > maxParts) {
                throw new PayloadTooLargeException(
                        "More than " + maxParts + " multipart parts (ninja.http.maxFormFields)");
            }
            Map<String, String> headers = readPartHeaders(in);
            Optional<ContentDisposition> contentDisposition = ContentDisposition.parse(headers.get("Content-Disposition"));
            Optional<String> contentType = Optional.ofNullable(headers.get("Content-Type"));

            if (contentDisposition.isEmpty()) {
                // a part without name can't be passed on: skip it
                done = copyPartBody(in, delimiter, OutputStream.nullOutputStream());

            } else if (contentDisposition.get().filename().isPresent()) {
                String name = contentDisposition.get().name();
                Path tempFile = Files.createTempFile("ninjax-upload-", ".tmp");
                tempFilesToDelete.add(tempFile);
                try (OutputStream out = Files.newOutputStream(tempFile)) {
                    done = copyPartBody(in, delimiter, out);
                }
                MultipartFile file = new MultipartFile(name, contentDisposition.get().filename().get(), contentType,
                        Files.size(tempFile), tempFile);
                parts.filesByField().computeIfAbsent(name, key -> new ArrayList<>()).add(file);

            } else {
                LimitedByteArrayOutputStream value = new LimitedByteArrayOutputStream(maxInMemoryBytes);
                done = copyPartBody(in, delimiter, value);
                Charset charset = FormParser.charsetOf(contentType.orElse("")).orElse(StandardCharsets.UTF_8);
                parts.fields().computeIfAbsent(contentDisposition.get().name(), key -> new ArrayList<>())
                        .add(new String(stripSingleTrailingNewline(value.toByteArray()), charset));
            }
        }
        return parts;
    }

    /**
     * Copies the part's body to out, up to and including the next delimiter.
     *
     * @return true if it was the final delimiter
     */
    private static boolean copyPartBody(MultipartInput in, byte[] delimiter, OutputStream out) throws IOException {
        if (!in.copyUntil(delimiter, out)) {
            throw new EOFException("Unexpected EOF in multipart body");
        }
        return isFinalDelimiter(in);
    }

    /**
     * Reads what follows a delimiter: "--" ends the body (anything after it is ignored), CRLF (or LF) starts the
     * next part.
     */
    private static boolean isFinalDelimiter(MultipartInput in) throws IOException {
        int first = in.read();
        if (first == '\n') {
            return false;
        }
        int second = in.read();
        if (first == '-' && second == '-') {
            return true;
        }
        if (first == '\r' && second == '\n') {
            return false;
        }
        throw new IOException("Malformed multipart boundary trailer: expected CRLF or --");
    }

    private static Map<String, String> readPartHeaders(MultipartInput in) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        while (true) {
            Optional<String> line = readHeaderLine(in);
            if (line.isEmpty()) {
                throw new EOFException("Unexpected EOF in multipart headers");
            }
            if (line.get().isEmpty()) {
                return headers;
            }
            int colon = line.get().indexOf(':');
            if (colon > 0) {
                headers.put(line.get().substring(0, colon).trim(), line.get().substring(colon + 1).trim());
            }
        }
    }

    /**
     * @return the next line without its CRLF (or LF), or empty at the end of the stream
     */
    private static Optional<String> readHeaderLine(MultipartInput in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        while (true) {
            int c = in.read();
            if (c == -1) {
                return line.size() == 0 ? Optional.empty() : Optional.of(line.toString(StandardCharsets.ISO_8859_1));
            }
            if (c == '\n') {
                byte[] bytes = line.toByteArray();
                int length = bytes.length > 0 && bytes[bytes.length - 1] == '\r' ? bytes.length - 1 : bytes.length;
                return Optional.of(new String(bytes, 0, length, StandardCharsets.ISO_8859_1));
            }
            line.write(c);
        }
    }

    private static byte[] stripSingleTrailingNewline(byte[] raw) {
        if (raw.length >= 2 && raw[raw.length - 2] == '\r' && raw[raw.length - 1] == '\n') {
            return Arrays.copyOf(raw, raw.length - 2);
        }
        if (raw.length >= 1 && raw[raw.length - 1] == '\n') {
            return Arrays.copyOf(raw, raw.length - 1);
        }
        return raw;
    }

    /**
     * The interesting parts of a "Content-Disposition: form-data; name="title"; filename="a.txt"" header.
     */
    private record ContentDisposition(String name, Optional<String> filename) {

        /**
         * @return empty if the header is missing or has no name
         */
        static Optional<ContentDisposition> parse(String headerValue) {
            if (headerValue == null) {
                return Optional.empty();
            }
            Map<String, String> parameters = new HashMap<>();
            for (String parameter : headerValue.split(";")) {
                int eq = parameter.indexOf('=');
                if (eq > 0) {
                    parameters.put(parameter.substring(0, eq).trim().toLowerCase(Locale.ROOT),
                            unquote(parameter.substring(eq + 1).trim()));
                }
            }
            return Optional.ofNullable(parameters.get("name"))
                    .map(name -> new ContentDisposition(name, Optional.ofNullable(parameters.get("filename"))));
        }

        private static String unquote(String value) {
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                return value.substring(1, value.length() - 1);
            }
            return value;
        }
    }

    /**
     * Collects a text field in memory and rejects it with 413 once it grows beyond maxBytes. Text fields end up as
     * String parameters in memory anyway, so writing big ones to a temp file first would not save any memory.
     */
    private static final class LimitedByteArrayOutputStream extends OutputStream {

        private final long maxBytes;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        LimitedByteArrayOutputStream(long maxBytes) {
            this.maxBytes = maxBytes;
        }

        @Override
        public void write(int b) throws IOException {
            ensureRoomFor(1);
            bytes.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            ensureRoomFor(len);
            bytes.write(b, off, len);
        }

        byte[] toByteArray() {
            return bytes.toByteArray();
        }

        private void ensureRoomFor(int incoming) throws PayloadTooLargeException {
            if ((long) bytes.size() + incoming > maxBytes) {
                throw new PayloadTooLargeException("Multipart text field exceeded maxInMemoryBytes=" + maxBytes);
            }
        }
    }

    /**
     * Buffered reader over the multipart body. It works on chunks instead of single bytes, so scanning for a
     * boundary costs one array search per chunk rather than a method call and an array copy per byte.
     *
     * The buffer holds unread bytes in buf[pos..end). Bytes after a found boundary stay in the buffer, so the next
     * part's headers are read from the same buffer.
     */
    private static final class MultipartInput {

        private static final int BUFFER_SIZE = 64 * 1024;

        private final InputStream in;
        // copyUntil keeps up to needle.length + 1 unread bytes when refilling. Boundaries are at most 72 bytes
        // ("--" + 70), so there is always room left to read more.
        private final byte[] buf = new byte[BUFFER_SIZE];
        private int pos;
        private int end;

        MultipartInput(InputStream in) {
            this.in = in;
        }

        /**
         * @return the next byte (0-255), or -1 at the end of the stream
         */
        int read() throws IOException {
            if (pos == end && !fill()) {
                return -1;
            }
            return buf[pos++] & 0xff;
        }

        /**
         * Copies bytes to out until needle is found and consumes the needle. A CRLF directly in front of the needle
         * belongs to the delimiter and is not copied.
         *
         * @return false at the end of the stream before the needle was found
         */
        boolean copyUntil(byte[] needle, OutputStream out) throws IOException {
            while (true) {
                int idx = indexOf(needle, pos, end);
                if (idx >= 0) {
                    // only bytes from pos on belong to this body, and the CRLF in front of a needle is never
                    // copied early (see below), so it is always at or after pos
                    int dataEnd = idx;
                    if (idx - pos >= 2 && buf[idx - 2] == '\r' && buf[idx - 1] == '\n') {
                        dataEnd = idx - 2;
                    }
                    out.write(buf, pos, dataEnd - pos);
                    pos = idx + needle.length;
                    return true;
                }

                // No match yet. The last needle.length - 1 bytes could be the start of a needle that continues in
                // the next read, and the 2 bytes before that could be its CRLF. Everything in front of those bytes
                // is plain data and is copied in one go.
                int safeEnd = end - (needle.length + 1);
                if (safeEnd > pos) {
                    out.write(buf, pos, safeEnd - pos);
                    pos = safeEnd;
                }

                if (!fill()) {
                    return false;
                }
            }
        }

        private int indexOf(byte[] needle, int from, int to) {
            byte first = needle[0];
            for (int i = from; i <= to - needle.length; i++) {
                if (buf[i] == first && Arrays.equals(buf, i, i + needle.length, needle, 0, needle.length)) {
                    return i;
                }
            }
            return -1;
        }

        /**
         * Moves the unread bytes to the front of the buffer and reads more after them.
         *
         * @return false at the end of the stream
         */
        private boolean fill() throws IOException {
            if (pos > 0) {
                System.arraycopy(buf, pos, buf, 0, end - pos);
                end -= pos;
                pos = 0;
            }
            int r;
            do {
                r = in.read(buf, end, buf.length - end);
            } while (r == 0);
            if (r < 0) {
                return false;
            }
            end += r;
            return true;
        }
    }
}
