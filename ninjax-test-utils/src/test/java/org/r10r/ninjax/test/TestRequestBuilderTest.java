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
package org.r10r.ninjax.test;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.Request;

class TestRequestBuilderTest {

    @Test
    void headers_arePassedToTheRequest() {
        // given
        TestRequestBuilder builder = TestRequestBuilder.create("POST", "/tasks")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .headers(Map.of("X-Multi", List.of("a", "b")));

        // when
        Request request = builder.build();

        // then
        assertThat(request.getHeaders().get("content-type")).isEqualTo(Optional.of("application/x-www-form-urlencoded"));
        assertThat(request.getHeaders().getAll("X-Multi")).containsExactly("a", "b").inOrder();
    }

    @Test
    void methodPathParametersParametersBodyAndSession_arePassedToTheRequest() throws IOException {
        // given
        TestRequestBuilder builder = TestRequestBuilder.create("PUT", "/tasks/{id}")
                .requestPath("/tasks/42")
                .parameter("title", "Buy milk")
                .parameter("tag", "a", "b")
                .body("{\"done\":true}")
                .session(new NinjaSession(Map.of("userId", "7")));

        // when
        Request request = builder.build();

        // then
        assertThat(request.getHttpMethod()).isEqualTo("PUT");
        assertThat(request.getPathParameter("id")).isEqualTo(Optional.of("42"));
        assertThat(request.getParameters().get("title")).isEqualTo(Optional.of("Buy milk"));
        assertThat(request.getParameters().getAll("tag")).containsExactly("a", "b").inOrder();
        assertThat(new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8))
                .isEqualTo("{\"done\":true}");
        assertThat(request.getNinjaSession().flatMap(s -> s.get("userId"))).isEqualTo(Optional.of("7"));
    }

    @Test
    void remoteAddress_defaultsToLocalhost_andCanBeSet() {
        // when
        Request defaultRequest = TestRequestBuilder.create("GET", "/").build();
        Request requestFromElsewhere = TestRequestBuilder.create("GET", "/").remoteAddress("203.0.113.7").build();

        // then
        assertThat(defaultRequest.getRemoteAddress()).isEqualTo("127.0.0.1");
        assertThat(requestFromElsewhere.getRemoteAddress()).isEqualTo("203.0.113.7");
    }

    @Test
    void requestPathNotMatchingTheRoute_fails() {
        // given
        TestRequestBuilder builder = TestRequestBuilder.create("GET", "/tasks/{id: [0-9]+}").requestPath("/tasks/abc");

        // when / then
        assertThrows(IllegalArgumentException.class, builder::build);
    }
}
