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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RequestBuilderTest {

    @Test
    void builderWithoutAnySettings_isAnEmptyGetRequestToRoot() throws IOException {
        // when
        Request request = Request.builder().build();

        // then
        assertThat(request.getHttpMethod()).isEqualTo("GET");
        assertThat(request.getRequestPath()).isEqualTo("/");
        assertThat(request.getInputStream().readAllBytes()).isEmpty();
        assertThat(request.getFiles("file")).isEmpty();
        assertThat(request.getHeaders().getHeaders()).isEmpty();
        assertThat(request.getParameters().getParameters()).isEmpty();
        assertThat(request.getNinjaCookies()).isEmpty();
        assertThat(request.getNinjaSession()).isEmpty();
        assertThat(request.getPathParameters()).isEmpty();
        assertThat(request.getRemoteAddress()).isEqualTo("127.0.0.1");
    }

    @Test
    void toBuilder_keepsEverything() {
        // given
        Request original = Request.builder()
                .httpMethod("POST")
                .requestPath("/tasks")
                .ninjaSession(new NinjaSession(Map.of("userId", "7")))
                .parameters(new Request.Parameters(Map.of("title", List.of("Buy milk"))))
                .remoteAddress("203.0.113.7")
                .build();

        // when
        Request copy = original.toBuilder().requestPath("/other").build();

        // then
        assertThat(copy.getHttpMethod()).isEqualTo("POST");
        assertThat(copy.getRequestPath()).isEqualTo("/other");
        assertThat(copy.getNinjaSession().flatMap(s -> s.get("userId"))).isEqualTo(Optional.of("7"));
        assertThat(copy.getParameters().get("title")).isEqualTo(Optional.of("Buy milk"));
        assertThat(copy.getRemoteAddress()).isEqualTo("203.0.113.7");
    }

    @Test
    void withoutNinjaSession_removesTheSession() {
        // given
        Request withSession = Request.builder().ninjaSession(new NinjaSession()).build();

        // when
        Request withoutSession = withSession.toBuilder().withoutNinjaSession().build();

        // then
        assertThat(withoutSession.getNinjaSession()).isEmpty();
    }

    @Test
    void parameters_areImmutable_evenIfTheSourceChanges() {
        // given
        List<String> values = new ArrayList<>(List.of("a"));
        Request.Parameters parameters = new Request.Parameters(Map.of("tag", values));

        // when the source list changes afterwards
        values.add("b");

        // then the parameters don't change, and they can't be changed
        assertThat(parameters.getAll("tag")).containsExactly("a");
        assertThrows(UnsupportedOperationException.class, () -> parameters.getAll("tag").add("c"));
        assertThrows(UnsupportedOperationException.class, () -> parameters.getParameters().put("x", List.of()));
    }

    @Test
    void parameters_getReturnsFirstValue_getAllReturnsAll() {
        // given
        Request.Parameters parameters = new Request.Parameters(Map.of("tag", List.of("a", "b")));

        // when / then
        assertThat(parameters.get("tag")).isEqualTo(Optional.of("a"));
        assertThat(parameters.getAll("tag")).containsExactly("a", "b").inOrder();
        assertThat(parameters.get("missing")).isEmpty();
        assertThat(parameters.getAll("missing")).isEmpty();
    }

    @Test
    void parameters_getIntAndGetLong_parseWholeNumbers() {
        // given
        Request.Parameters parameters = new Request.Parameters(Map.of(
                "page", List.of("2", "3"),
                "id", List.of("9007199254740993"),
                "negative", List.of("-5"),
                "padded", List.of(" 42 ")));

        // when / then
        assertThat(parameters.getInt("page")).hasValue(2); // the first value
        assertThat(parameters.getLong("id")).hasValue(9007199254740993L);
        assertThat(parameters.getInt("negative")).hasValue(-5);
        assertThat(parameters.getInt("padded")).hasValue(42);
    }

    @Test
    void parameters_getIntAndGetLong_areEmptyForMissingOrInvalidNumbers() {
        // given
        Request.Parameters parameters = new Request.Parameters(Map.of(
                "text", List.of("abc"),
                "empty", List.of(""),
                "decimal", List.of("1.5"),
                "tooLargeForInt", List.of("2147483648")));

        // when / then
        assertThat(parameters.getInt("missing")).isEmpty();
        assertThat(parameters.getLong("missing")).isEmpty();
        assertThat(parameters.getInt("text")).isEmpty();
        assertThat(parameters.getLong("empty")).isEmpty();
        assertThat(parameters.getLong("decimal")).isEmpty();
        assertThat(parameters.getInt("tooLargeForInt")).isEmpty();
        assertThat(parameters.getLong("tooLargeForInt")).hasValue(2147483648L);
    }
}
