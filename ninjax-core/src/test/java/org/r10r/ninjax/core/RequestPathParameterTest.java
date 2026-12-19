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

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestPathParameterTest {

    private static Request requestWithRawPathParameter(String rawValue) {
        return Request.builder()
                .requestPath("/p/" + rawValue)
                .pathParameters(Map.of("v", rawValue))
                .inputStreamGetter(InputStream::nullInputStream)
                .fileItemsGetter(fieldName -> List.of())
                .headers(new Request.Headers())
                .parameters(new Request.Parameters())
                .build();
    }

    @Test
    void percentEncodedCharacters_areDecoded() {
        // given
        Request request = requestWithRawPathParameter("my%20name%C3%A4");

        // when / then
        assertThat(request.getPathParameter("v")).hasValue("my nameä");
    }

    @Test
    void plus_staysPlus() {
        // given
        Request request = requestWithRawPathParameter("a+b");

        // when / then
        assertThat(request.getPathParameter("v")).hasValue("a+b");
    }

    @Test
    void encodedPercent_isDecodedOnlyOnce() {
        // given
        Request request = requestWithRawPathParameter("100%2525");

        // when / then
        assertThat(request.getPathParameter("v")).hasValue("100%25");
    }

    @Test
    void invalidEncoding_isEmptyInsteadOfThrowing() {
        // given
        Request request = requestWithRawPathParameter("100%");

        // when / then
        assertThat(request.getPathParameter("v")).isEmpty();
    }

    @Test
    void unknownParameter_isEmpty() {
        // given
        Request request = requestWithRawPathParameter("x");

        // when / then
        assertThat(request.getPathParameter("unknown")).isEmpty();
    }
}
