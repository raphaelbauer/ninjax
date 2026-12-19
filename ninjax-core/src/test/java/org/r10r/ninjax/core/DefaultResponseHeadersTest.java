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

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DefaultResponseHeadersTest {

    @Test
    void addsNosniff_whenResultDoesNotSetIt() {
        // given
        Map<String, List<String>> resultHeaders = Map.of("Location", List.of("/"));

        // when
        Map<String, String> missing = DefaultResponseHeaders.missingIn(resultHeaders);

        // then
        assertThat(missing).containsExactly("X-Content-Type-Options", "nosniff");
    }

    @Test
    void keepsValueOfResult_evenIfNameDiffersInCase() {
        // given
        Map<String, List<String>> resultHeaders = Map.of("x-content-type-options", List.of("custom"));

        // when
        Map<String, String> missing = DefaultResponseHeaders.missingIn(resultHeaders);

        // then
        assertThat(missing).isEmpty();
    }

    @Test
    void htmlAndText_declareUtf8() {
        // when
        Result html = Result.builder().html("<p>ä</p>").build();
        Result text = Result.builder().text("ä").build();

        // then
        assertThat(html.contentType()).isEqualTo("text/html; charset=utf-8");
        assertThat(text.contentType()).isEqualTo("text/plain; charset=utf-8");
    }
}
