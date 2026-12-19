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

import static com.google.common.truth.Truth.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testhelper.RequestTestHelper;

class AssetsControllerTest {

    private AssetsController controller;

    @BeforeEach
    void setUp() {
        controller = new AssetsController();
    }

    @Test
    void serveStatic_existingFileViaPathParam_returns200_andStreamsContent_andSetsMimeType() throws Exception {
        // Route has a path parameter {fileName} which Request will derive.
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName}",
                "GET",
                "/assets/hello.txt"
        );

        Result r = controller.serveStatic(req);

        assertThat(r.status()).isEqualTo(Result.SC_200_OK);
        assertThat(r.contentType()).isEqualTo("text/plain");
        assertThat(r.outputStreamRenderer()).isPresent();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        r.outputStreamRenderer().get().streamTo(baos);

        assertThat(baos.toString(StandardCharsets.UTF_8)).isEqualTo("hello world");
    }

    @Test
    void serveStatic_existingFileInSubdirectory_returns200_andStreamsContent() throws Exception {
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}", // matches sub directories, too
                "GET",
                "/assets/sub/inner.txt"
        );

        Result r = controller.serveStatic(req);

        assertThat(r.status()).isEqualTo(Result.SC_200_OK);
        assertThat(r.outputStreamRenderer()).isPresent();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        r.outputStreamRenderer().get().streamTo(baos);

        assertThat(baos.toString(StandardCharsets.UTF_8)).isEqualTo("inner");
    }

    @Test
    void serveStatic_missingFile_returns404_andNoRenderer() {
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName}",
                "GET",
                "/assets/does-not-exist.txt"
        );

        Result r = controller.serveStatic(req);

        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
        assertThat(r.outputStreamRenderer()).isEmpty();
    }

    @Test
    void serveStatic_directoryTraversalAttempt_returns404() {
        // controller should reject `../` in the resolved path
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}", // matches sub directories, too
                "GET",
                "/assets/../secret.txt"
        );

        Result r = controller.serveStatic(req);

        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
        assertThat(r.outputStreamRenderer()).isEmpty();
    }

    @Test
    void serveStatic_backslashTraversal_doesNotLeaveTheAssetsFolder() {
        // given: a file outside of assets/ that must never be served. On a directory classpath (like the test
        // classpath) the classloader resolves "assets/../conf/application.conf" to it.
        assertThat(getClass().getResource("/conf/application.conf")).isNotNull();
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}",
                "GET",
                "/assets/..%5Cconf%5Capplication.conf" // "..\conf\application.conf"
        );

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
        assertThat(r.outputStreamRenderer()).isEmpty();
    }

    @Test
    void serveStatic_backslashInsideTheAssetsFolder_returns404() {
        // given
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}",
                "GET",
                "/assets/sub%5Cinner.txt"
        );

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
    }

    @Test
    void serveStatic_percentEncodedDotDot_returns404() {
        // given
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}",
                "GET",
                "/assets/%2e%2e/conf/application.conf"
        );

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
    }

    @Test
    void serveStatic_nulCharacter_returns404_insteadOfThrowing() {
        // given
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}",
                "GET",
                "/assets/hello.txt%00.png"
        );

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
    }

    @Test
    void serveStatic_dotAndEmptySegments_areIgnored() throws Exception {
        // given
        Request req = RequestTestHelper.createTestRequest(
                "/assets/{fileName: .*}",
                "GET",
                "/assets/./sub//inner.txt"
        );

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_200_OK);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        r.outputStreamRenderer().get().streamTo(baos);
        assertThat(baos.toString(StandardCharsets.UTF_8)).isEqualTo("inner");
    }

    @Test
    void toResourceName_keepsPathsInsideTheAssetsFolder() {
        assertThat(AssetsController.toResourceName("css/app.css")).hasValue("/assets/css/app.css");
        assertThat(AssetsController.toResourceName("/assets/css/app.css")).hasValue("/assets/css/app.css");
        assertThat(AssetsController.toResourceName("/favicon.ico")).hasValue("/assets/favicon.ico");
        assertThat(AssetsController.toResourceName("a/./b//c.txt")).hasValue("/assets/a/b/c.txt");
        assertThat(AssetsController.toResourceName("...")).hasValue("/assets/..."); // a valid file name
    }

    @Test
    void toResourceName_rejectsEverythingThatCouldLeaveTheAssetsFolder() {
        assertThat(AssetsController.toResourceName("")).isEmpty();
        assertThat(AssetsController.toResourceName("/")).isEmpty();
        assertThat(AssetsController.toResourceName("../secret.txt")).isEmpty();
        assertThat(AssetsController.toResourceName("css/../../secret.txt")).isEmpty();
        assertThat(AssetsController.toResourceName("..\\conf\\application.conf")).isEmpty();
        assertThat(AssetsController.toResourceName("css\\app.css")).isEmpty();
        assertThat(AssetsController.toResourceName("app.css\0.png")).isEmpty();
    }

    @Test
    void serveStatic_fallsBackToRequestPath_whenNoPathParam() throws Exception {
        // Use a route without path params so getPathParameter("fileName") is empty
        Request req = RequestTestHelper.createTestRequest(
                "/favicon.ico",
                "GET",
                "/favicon.ico" // AssetsController will use requestPath as fallback
        );

        // For this to pass, put favicon.ico under /assets/ in test resources
        Result r = controller.serveStatic(req);

        assertThat(r.status()).isEqualTo(Result.SC_200_OK);
        assertThat(r.outputStreamRenderer()).isPresent();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        r.outputStreamRenderer().get().streamTo(baos);

        // adapt assertion to whatever content you place in assets/favicon.ico
        String body = baos.toString(StandardCharsets.UTF_8);
        assertThat(body).isNotEmpty();
    }

    @Test
    void serveStatic_setsAnEtagFromTheContent_andCacheControlNoCache() {
        // given
        Request req = assetRequest("/assets/hello.txt", Map.of());

        // when
        Result first = controller.serveStatic(req);
        Result second = controller.serveStatic(req);

        // then: length 11 (0xb) and CRC32 0x0d4a1185 of "hello world"
        assertThat(first.headers().get("ETag")).containsExactly("\"b-d4a1185\"");
        assertThat(first.headers().get("Cache-Control")).containsExactly("no-cache");
        assertThat(second.headers().get("ETag")).isEqualTo(first.headers().get("ETag"));
    }

    @Test
    void serveStatic_matchingIfNoneMatch_returns304WithoutBody() {
        // given
        Request req = assetRequest("/assets/hello.txt", Map.of("If-None-Match", List.of("\"b-d4a1185\"")));

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_304_NOT_MODIFIED);
        assertThat(r.outputStreamRenderer()).isEmpty();
        assertThat(r.contentType()).isEqualTo("text/plain");
        assertThat(r.headers().get("ETag")).containsExactly("\"b-d4a1185\"");
        assertThat(r.headers().get("Cache-Control")).containsExactly("no-cache");
    }

    @Test
    void serveStatic_ifNoneMatchWithAnotherEtag_returns200WithBody() {
        // given: the browser has an older version of the file
        Request req = assetRequest("/assets/hello.txt", Map.of("If-None-Match", List.of("\"b-11111111\"")));

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_200_OK);
        assertThat(r.outputStreamRenderer()).isPresent();
    }

    @Test
    void serveStatic_folder_returns404() {
        // given: on a directory classpath the classloader would return a listing of the folder
        assertThat(getClass().getResource("/assets/sub")).isNotNull();
        Request req = assetRequest("/assets/sub", Map.of());

        // when
        Result r = controller.serveStatic(req);

        // then
        assertThat(r.status()).isEqualTo(Result.SC_404_NOT_FOUND);
    }

    @Test
    void isFolder_findsFoldersInAJar() throws Exception {
        // given: a JAR with the folder entry "assets/sub/", like the ones Maven builds
        Path jar = Files.createTempFile("assets-", ".jar");
        jar.toFile().deleteOnExit(); // the JDK keeps JARs it opened for URLs open
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("assets/sub/"));
            zip.putNextEntry(new ZipEntry("assets/sub/inner.txt"));
            zip.write("inner".getBytes(StandardCharsets.UTF_8));
        }
        String jarUrl = "jar:" + jar.toUri() + "!/";

        // when / then: the classloader finds the folder entry also without the trailing slash
        assertThat(AssetsController.isFolder(URI.create(jarUrl + "assets/sub").toURL())).isTrue();
        assertThat(AssetsController.isFolder(URI.create(jarUrl + "assets/sub/inner.txt").toURL())).isFalse();
    }

    @Test
    void isFolder_findsFoldersOnADirectoryClasspath() {
        URL folder = getClass().getResource("/assets/sub");
        URL file = getClass().getResource("/assets/sub/inner.txt");

        assertThat(AssetsController.isFolder(folder)).isTrue();
        assertThat(AssetsController.isFolder(file)).isFalse();
    }

    @Test
    void serveStatic_changedFile_getsANewEtag() throws Exception {
        // given: a file in the assets folder of the test classpath (a directory, like with exec:java)
        Path assetsFolder = Path.of(getClass().getResource("/assets/hello.txt").toURI()).getParent();
        Path file = assetsFolder.resolve("changing-" + System.nanoTime() + ".txt");
        try {
            Files.writeString(file, "version 1");
            Files.setLastModifiedTime(file, FileTime.fromMillis(1_000_000_000_000L));
            Request req = assetRequest("/assets/" + file.getFileName(), Map.of());
            String etagOfVersion1 = controller.serveStatic(req).headers().get("ETag").getFirst();

            // when
            Files.writeString(file, "version 2");
            Files.setLastModifiedTime(file, FileTime.fromMillis(1_000_000_001_000L));
            String etagOfVersion2 = controller.serveStatic(req).headers().get("ETag").getFirst();

            // then
            assertThat(etagOfVersion2).isNotEqualTo(etagOfVersion1);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void matchesIfNoneMatch_comparesListsWeaklyAndAcceptsStar() {
        String etag = "\"b-d4a1185\"";

        assertThat(AssetsController.matchesIfNoneMatch(List.of(etag), etag)).isTrue();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("W/" + etag), etag)).isTrue();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("\"other\", " + etag), etag)).isTrue();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("\"other\"", etag), etag)).isTrue();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("*"), etag)).isTrue();

        assertThat(AssetsController.matchesIfNoneMatch(List.of(), etag)).isFalse();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("\"other\""), etag)).isFalse();
        assertThat(AssetsController.matchesIfNoneMatch(List.of("b-d4a1185"), etag)).isFalse(); // not quoted
    }

    @Test
    void mimeTypeOf_knowsCommonWebFilesTheJdkDoesNotKnow() {
        assertThat(AssetsController.mimeTypeOf("/assets/app.mjs")).isEqualTo("text/javascript");
        assertThat(AssetsController.mimeTypeOf("/assets/app.js.map")).isEqualTo("application/json");
        assertThat(AssetsController.mimeTypeOf("/assets/site.webmanifest")).isEqualTo("application/manifest+json");
        assertThat(AssetsController.mimeTypeOf("/assets/favicon.ico")).isEqualTo("image/x-icon");
        assertThat(AssetsController.mimeTypeOf("/assets/photo.avif")).isEqualTo("image/avif");
        assertThat(AssetsController.mimeTypeOf("/assets/fonts/inter.woff")).isEqualTo("font/woff");
        assertThat(AssetsController.mimeTypeOf("/assets/fonts/inter.WOFF2")).isEqualTo("font/woff2");
        assertThat(AssetsController.mimeTypeOf("/assets/fonts/inter.ttf")).isEqualTo("font/ttf");
        assertThat(AssetsController.mimeTypeOf("/assets/fonts/inter.otf")).isEqualTo("font/otf");
    }

    @Test
    void mimeTypeOf_fallsBackToTheJdk_andToOctetStream() {
        assertThat(AssetsController.mimeTypeOf("/assets/css/app.css")).isEqualTo("text/css");
        assertThat(AssetsController.mimeTypeOf("/assets/logo.png")).isEqualTo("image/png");
        assertThat(AssetsController.mimeTypeOf("/assets/data.unknown")).isEqualTo("application/octet-stream");
        assertThat(AssetsController.mimeTypeOf("/assets/map")).isEqualTo("application/octet-stream"); // no extension
    }

    private static Request assetRequest(String requestPath, Map<String, List<String>> headers) {
        return RequestTestHelper.createTestRequest("/assets/{fileName: .*}", "GET", requestPath)
                .toBuilder()
                .headers(new Request.Headers(headers))
                .build();
    }
}
