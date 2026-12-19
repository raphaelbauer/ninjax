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
import java.nio.charset.StandardCharsets;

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
}
