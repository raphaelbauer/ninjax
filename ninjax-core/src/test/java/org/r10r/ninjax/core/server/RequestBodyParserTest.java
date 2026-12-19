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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.PayloadTooLargeException;

class RequestBodyParserTest {

    @Test
    void parse_queryOnly_doesNotConsumeBody() throws Exception {
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("GET")
                .uri("http://localhost/test?x=1&x=2&y=hi")
                .header("Content-Type", "")
                .bodyBytes(new byte[0])
                .build();

        List<Path> toDelete = new ArrayList<>();
        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, toDelete, 10_000, 10_000, 1000);

        assertFalse(parsed.bodyAlreadyConsumed());
        assertEquals(List.of("1", "2"), parsed.parameters().get("x"));
        assertEquals(List.of("hi"), parsed.parameters().get("y"));
        assertTrue(parsed.filesByField().isEmpty());
    }

    @Test
    void parse_urlEncoded_mergesWithQueryAndConsumesBody() throws Exception {
        byte[] body = "a=fromBody&b=2".getBytes(StandardCharsets.UTF_8);

        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/form?a=fromQuery")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                .bodyBytes(body)
                .build();

        List<Path> toDelete = new ArrayList<>();
        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, toDelete, 10_000, 10_000, 1000);

        assertTrue(parsed.bodyAlreadyConsumed());
        // query first then body appended
        assertEquals(List.of("fromQuery", "fromBody"), parsed.parameters().get("a"));
        assertEquals(List.of("2"), parsed.parameters().get("b"));
    }

    @Test
    void parse_multipart_parsesFieldStripsSingleTrailingCrlf_andExtractsFile() throws Exception {
        String boundary = "BOUNDARY123";

        // Field value has trailing CRLF as it appears before boundary; helper should strip exactly one CRLF/LF.
        byte[] multipart = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "hello\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n"
                + "Content-Type: text/plain\r\n"
                + "\r\n"
                + "FILEDATA\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1);

        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .bodyBytes(multipart)
                .build();

        // multipartTempFiles is cleaned up after each test
        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, multipartTempFiles, 100_000, 100_000, 1000);

        assertTrue(parsed.bodyAlreadyConsumed());
        assertEquals("hello", parsed.parameters().get("title").get(0)); // CRLF stripped

        assertEquals(1, parsed.files("file").size());

        var mf = parsed.files("file").get(0);
        assertEquals("file", mf.fieldName());
        assertEquals("a.txt", mf.submittedFileName());
        assertEquals(Optional.of("text/plain"), mf.contentType());
        assertEquals(8, mf.size());

        String fileContent = Files.readString(mf.tempFile(), StandardCharsets.ISO_8859_1);
        assertEquals("FILEDATA", fileContent);

        // temp file path is returned to caller for deletion (server does this in finally)
        assertEquals(List.of(mf.tempFile()), multipartTempFiles);
    }

    @Test
    void parse_multipartTextFieldAboveInMemoryLimit_throwsPayloadTooLarge_withoutTempFile() {
        // given
        String boundary = "BOUNDARY123";
        byte[] multipart = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "x".repeat(200) + "\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1);
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .bodyBytes(multipart)
                .build();
        List<Path> toDelete = new ArrayList<>();

        // when
        assertThrows(PayloadTooLargeException.class,
                () -> RequestBodyParser.parse(ex, toDelete, 100_000, 100, 1000));

        // then
        assertTrue(toDelete.isEmpty());
    }

    @Test
    void parse_multipartTextFieldWithinInMemoryLimit_isParsed() throws Exception {
        // given
        String boundary = "BOUNDARY123";
        byte[] multipart = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "x".repeat(100) + "\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1);
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .bodyBytes(multipart)
                .build();
        List<Path> toDelete = new ArrayList<>();

        // when
        RequestBodyParser.ParsedBody parsed = RequestBodyParser.parse(ex, toDelete, 100_000, 100, 1000);

        // then
        assertEquals("x".repeat(100), parsed.parameters().get("title").get(0));
        assertTrue(toDelete.isEmpty());
    }

    @Test
    void parse_throwsPayloadTooLarge_whenContentLengthExceedsLimit() {
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/form")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Content-Length", "50")
                .bodyBytes("a=1".getBytes(StandardCharsets.UTF_8))
                .build();

        List<Path> toDelete = new ArrayList<>();

        assertThrows(PayloadTooLargeException.class, ()
                -> RequestBodyParser.parse(ex, toDelete, 10, 10_000, 1000));
    }

    @Test
    void parse_multipartBodyExceedingLimit_throwsPayloadTooLarge() {
        // given a valid multipart body larger than the limit, with no Content-Length
        // (exercises the streaming limit, not the Content-Length pre-check)
        String boundary = "BOUNDARY123";
        byte[] multipart = ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "hello\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1); // >> 10 bytes

        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .bodyBytes(multipart)
                .build();

        List<Path> toDelete = new ArrayList<>();

        // when / then the raw body trips the limit while streaming
        assertThrows(PayloadTooLargeException.class, ()
                -> RequestBodyParser.parse(ex, toDelete, 10, 10_000, 1000));
    }

    // ---------------- maxFormFields ----------------
    @Test
    void parse_urlEncodedBodyWithMoreFieldsThanAllowed_throwsPayloadTooLarge() {
        // given 11 pairs with the same name, like "a=1&a=1&..."
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/form")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .bodyBytes(bytes("a=1&".repeat(11)))
                .build();

        // when / then
        assertThrows(PayloadTooLargeException.class,
                () -> RequestBodyParser.parse(ex, new ArrayList<>(), 10_000, 10_000, 10));
    }

    @Test
    void parse_urlEncodedBodyWithExactlyMaxFields_isParsed() throws Exception {
        // given
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/form")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .bodyBytes(bytes("a=1&".repeat(10)))
                .build();

        // when
        RequestBodyParser.ParsedBody parsed = RequestBodyParser.parse(ex, new ArrayList<>(), 10_000, 10_000, 10);

        // then
        assertEquals(10, parsed.parameters().get("a").size());
    }

    @Test
    void parse_queryStringWithMoreFieldsThanAllowed_throwsPayloadTooLarge() {
        // given
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("GET")
                .uri("http://localhost/search?" + "q=1&".repeat(11))
                .build();

        // when / then
        assertThrows(PayloadTooLargeException.class,
                () -> RequestBodyParser.parse(ex, new ArrayList<>(), 10_000, 10_000, 10));
    }

    @Test
    void parse_multipartWithMorePartsThanAllowed_throwsPayloadTooLarge_beforeCreatingMoreTempFiles() {
        // given 11 empty file parts, each of them would become a temp file
        String boundary = "xyz";
        String part = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"f\"; filename=\"a.txt\"\r\n\r\n\r\n";
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .bodyBytes(bytes(part.repeat(11) + "--" + boundary + "--\r\n"))
                .build();

        // when
        assertThrows(PayloadTooLargeException.class,
                () -> RequestBodyParser.parse(ex, multipartTempFiles, 10_000, 10_000, 10));

        // then only the allowed parts got a temp file
        assertEquals(10, multipartTempFiles.size());
    }

    // ---------------- multipart boundary scanning ----------------
    private final List<Path> multipartTempFiles = new ArrayList<>();

    @AfterEach
    void deleteMultipartTempFiles() throws IOException {
        for (Path p : multipartTempFiles) {
            Files.deleteIfExists(p);
        }
    }

    @Test
    void parse_multipartDelivered1To3BytesPerRead_findsDelimitersSplitAcrossReads() throws Exception {
        // given a body that arrives in tiny chunks, so every delimiter is split across several reads
        String boundary = "BOUNDARY123";
        byte[] multipart = ("preamble\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "hello\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n"
                + "\r\n"
                + "FILEDATA\r\n"
                + "--" + boundary + "--\r\n").getBytes(StandardCharsets.ISO_8859_1);

        // when
        RequestBodyParser.ParsedBody parsed = parseMultipart(boundary, new TrickleInputStream(multipart));

        // then
        assertEquals("hello", parsed.parameters().get("title").get(0));
        assertEquals("FILEDATA", Files.readString(parsed.files("file").get(0).tempFile(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void parse_multipartBinaryContentWithPartialDelimiters_keepsContentIntact() throws Exception {
        // given file content with every byte value and near-miss delimiters that must stay part of the data
        String boundary = "BOUNDARY123";
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        for (int i = 0; i < 256; i++) {
            content.write(i);
        }
        content.writeBytes(bytes("\r\n--BOUND\r\n-\r\n--\r\n--BOUNDARY12\r\n\r\n--BOUNDARX123-"));
        content.writeBytes(bytes("--BOUNDARY12"));
        byte[] expected = content.toByteArray();
        byte[] multipart = singleFileMultipart(boundary, expected);

        // when parsed from one stream and from a stream returning 1-3 bytes per read
        RequestBodyParser.ParsedBody parsed = parseMultipart(boundary, new ByteArrayInputStream(multipart));
        RequestBodyParser.ParsedBody trickled = parseMultipart(boundary, new TrickleInputStream(multipart));

        // then
        assertArrayEquals(expected, Files.readAllBytes(parsed.files("file").get(0).tempFile()));
        assertArrayEquals(expected, Files.readAllBytes(trickled.files("file").get(0).tempFile()));
    }

    @Test
    void parse_multipartWithManyAndEmptyParts_parsesEveryPart() throws Exception {
        // given 500 fields, an empty field and an empty file
        String boundary = "xyz";
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            body.append("--").append(boundary).append("\r\n")
                    .append("Content-Disposition: form-data; name=\"field\"\r\n\r\n")
                    .append("value").append(i).append("\r\n");
        }
        body.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"empty\"\r\n\r\n\r\n")
                .append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"emptyFile\"; filename=\"e.txt\"\r\n\r\n\r\n")
                .append("--").append(boundary).append("--\r\n");

        // when
        RequestBodyParser.ParsedBody parsed = parseMultipart(boundary, new ByteArrayInputStream(bytes(body.toString())));

        // then
        List<String> values = parsed.parameters().get("field");
        assertEquals(500, values.size());
        assertEquals("value0", values.get(0));
        assertEquals("value499", values.get(499));
        assertEquals("", parsed.parameters().get("empty").get(0));
        assertEquals(0, parsed.files("emptyFile").get(0).size());
    }

    @Test
    void parse_multipartWithLfOnlyLineEndings_parsesParts() throws Exception {
        // given a client that uses LF instead of CRLF everywhere
        String boundary = "xyz";
        byte[] multipart = bytes("--xyz\n"
                + "Content-Disposition: form-data; name=\"title\"\n"
                + "\n"
                + "hello\n"
                + "--xyz\n"
                + "Content-Disposition: form-data; name=\"other\"\n"
                + "\n"
                + "world\n"
                + "--xyz--\n");

        // when
        RequestBodyParser.ParsedBody parsed = parseMultipart(boundary, new ByteArrayInputStream(multipart));

        // then
        assertEquals("hello", parsed.parameters().get("title").get(0));
        assertEquals("world", parsed.parameters().get("other").get(0));
    }

    @Test
    void parse_largeMultipartUpload_isParsedCompletely() throws Exception {
        // given an 8 MiB random file
        String boundary = "----WebKitFormBoundary7MA4YWxkTrZu0gW";
        byte[] expected = new byte[8 * 1024 * 1024];
        new Random(42).nextBytes(expected);
        byte[] multipart = singleFileMultipart(boundary, expected);

        // when
        RequestBodyParser.ParsedBody parsed = parseMultipart(boundary, new ByteArrayInputStream(multipart));

        // then
        MultipartParser.MultipartFile file = parsed.files("file").get(0);
        assertEquals(expected.length, file.size());
        assertArrayEquals(expected, Files.readAllBytes(file.tempFile()));
    }

    @Test
    void parse_multipartEndingInsideBody_throwsEof() {
        // given a body that stops before the closing delimiter
        String boundary = "xyz";
        byte[] multipart = bytes("--xyz\r\n"
                + "Content-Disposition: form-data; name=\"title\"\r\n"
                + "\r\n"
                + "hello\r\n--xy");

        // when / then
        assertThrows(EOFException.class, ()
                -> parseMultipart(boundary, new ByteArrayInputStream(multipart)));
    }

    @Test
    void parse_multipartBoundaryLongerThan70Chars_isRejected() {
        // given a boundary longer than RFC 2046 allows
        String boundary = "a".repeat(71);
        byte[] multipart = singleFileMultipart(boundary, bytes("data"));

        // when / then
        assertThrows(IOException.class, ()
                -> parseMultipart(boundary, new ByteArrayInputStream(multipart)));
    }

    private RequestBodyParser.ParsedBody parseMultipart(String boundary, InputStream body) throws IOException {
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/upload")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .body(body)
                .build();
        return RequestBodyParser.parse(ex, multipartTempFiles, 20_000_000, 100_000, 1000);
    }

    private static byte[] singleFileMultipart(String boundary, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(bytes("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"data.bin\"\r\n"
                + "Content-Type: application/octet-stream\r\n"
                + "\r\n"));
        out.writeBytes(content);
        out.writeBytes(bytes("\r\n--" + boundary + "--\r\n"));
        return out.toByteArray();
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    // ---------------- input stream getter (non-form bodies) ----------------
    @Test
    void inputStreamGetter_jsonBodyExceedingLimit_throwsPayloadTooLargeWhenRead() throws Exception {
        // given a JSON (non-form) body larger than the limit, with no Content-Length
        // (so the Content-Length pre-check cannot catch it; mimics chunked encoding)
        byte[] body = "{\"name\":\"aaaaaaaaaaaaaaaaaaaa\"}".getBytes(StandardCharsets.UTF_8); // > 10 bytes
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/api")
                .header("Content-Type", "application/json")
                .bodyBytes(body)
                .build();

        List<Path> toDelete = new ArrayList<>();
        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, toDelete, 10, 10, 1000);

        // JSON bodies are not consumed during parsing, so the controller reads them via the getter
        assertFalse(parsed.bodyAlreadyConsumed());

        // when the controller reads the body the framework hands it
        var getter = RequestBodyParser.inputStreamGetter(ex, parsed, 10);

        // then the stream is bounded by maxUploadBytes
        assertThrows(PayloadTooLargeException.class,
                () -> getter.get().readAllBytes());
    }

    @Test
    void inputStreamGetter_jsonBodyWithinLimit_returnsBytes() throws Exception {
        // given a JSON body smaller than the limit
        byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8); // 7 bytes
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/api")
                .header("Content-Type", "application/json")
                .bodyBytes(body)
                .build();

        List<Path> toDelete = new ArrayList<>();
        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, toDelete, 10, 10, 1000);

        // when the controller reads the body
        var getter = RequestBodyParser.inputStreamGetter(ex, parsed, 10);
        byte[] read = getter.get().readAllBytes();

        // then it reads the full body without throwing
        assertArrayEquals(body, read);
    }

    @Test
    void inputStreamGetter_repeatedGetCalls_shareOneLimit() throws Exception {
        // given a 20 byte JSON body and a limit of 10 bytes
        byte[] body = "0123456789ABCDEFGHIJ".getBytes(StandardCharsets.UTF_8);
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/api")
                .header("Content-Type", "application/json")
                .bodyBytes(body)
                .build();

        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, new ArrayList<>(), 10, 10, 1000);
        var getter = RequestBodyParser.inputStreamGetter(ex, parsed, 10);

        // when the body is read in two steps via separate get() calls (e.g. a filter, then the controller)
        byte[] firstPart = getter.get().readNBytes(10);

        // then both calls return the same stream and the limit is not reset
        assertSame(getter.get(), getter.get());
        assertEquals(10, firstPart.length);
        assertThrows(PayloadTooLargeException.class,
                () -> getter.get().readNBytes(10));
    }

    @Test
    void inputStreamGetter_bodyAlreadyConsumed_returnsEmptyStream() throws Exception {
        // given a urlencoded body that was consumed during parsing
        FakeHttpExchange ex = FakeHttpExchange.builder()
                .method("POST")
                .uri("http://localhost/form")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .bodyBytes("a=1".getBytes(StandardCharsets.UTF_8))
                .build();

        RequestBodyParser.ParsedBody parsed
                = RequestBodyParser.parse(ex, new ArrayList<>(), 10, 10, 1000);

        // when the controller asks for the body
        byte[] read = RequestBodyParser.inputStreamGetter(ex, parsed, 10).get().readAllBytes();

        // then it is empty
        assertTrue(parsed.bodyAlreadyConsumed());
        assertEquals(0, read.length);
    }


    /**
     * InputStream that returns only 1 to 3 bytes per read, like a slow network.
     */
    static final class TrickleInputStream extends InputStream {

        private final byte[] data;
        private int pos;
        private int reads;

        TrickleInputStream(byte[] data) {
            this.data = data;
        }

        @Override
        public int read() {
            return pos < data.length ? data[pos++] & 0xff : -1;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            if (pos >= data.length) {
                return -1;
            }
            int n = Math.min(Math.min(len, 1 + reads++ % 3), data.length - pos);
            System.arraycopy(data, pos, b, off, n);
            pos += n;
            return n;
        }
    }

}
