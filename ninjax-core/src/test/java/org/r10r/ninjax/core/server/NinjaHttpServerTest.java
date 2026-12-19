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

import static com.google.common.truth.Truth.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Result;

class NinjaHttpServerTest {

    @Test
    void writeResponse_writesStatusHeadersCookiesAndBody() throws Exception {
        // given
        FakeHttpExchange exchange = FakeHttpExchange.builder().build();
        ServerResponse response = new ServerResponse(201, "text/plain; charset=utf-8",
                Map.of("X-Custom", List.of("a", "b")),
                List.of(NinjaCookie.builder("one", "1").build(), NinjaCookie.builder("two", "2").build()),
                OptionalLong.of(5), Optional.of(Result.BytesRenderer.utf8("hello")));

        // when
        NinjaHttpServer.writeResponse(exchange, response);

        // then
        assertThat(exchange.getResponseCode()).isEqualTo(201);
        assertThat(exchange.responseLength()).isEqualTo(5);
        assertThat(exchange.getResponseHeaders().getFirst("Content-Type")).isEqualTo("text/plain; charset=utf-8");
        assertThat(exchange.getResponseHeaders().get("X-Custom")).containsExactly("a", "b").inOrder();
        assertThat(exchange.getResponseHeaders().get("Set-Cookie")).containsExactly("one=1", "two=2").inOrder();
        assertThat(new String(exchange.responseBodyBytes(), StandardCharsets.UTF_8)).isEqualTo("hello");
    }

    @Test
    void responseLength_knownLength_isSentAsIs() {
        // given "ä" is 2 bytes in UTF-8
        ServerResponse response = responseWith(Result.BytesRenderer.utf8("<p>ä</p>"));

        // when / then
        assertThat(NinjaHttpServer.responseLength(response)).isEqualTo(9);
    }

    @Test
    void responseLength_emptyBody_isMinusOne_becauseZeroMeansChunked() {
        // given
        ServerResponse response = responseWith(Result.BytesRenderer.utf8(""));

        // when / then
        assertThat(NinjaHttpServer.responseLength(response)).isEqualTo(-1);
    }

    @Test
    void responseLength_streamWithUnknownLength_isZero_whichMeansChunked() {
        // given
        ServerResponse response = new ServerResponse(200, Result.TEXT_PLAIN, Map.of(), List.of(),
                OptionalLong.empty(), Optional.of(outputStream -> outputStream.write(1)));

        // when / then
        assertThat(NinjaHttpServer.responseLength(response)).isEqualTo(0);
    }

    @Test
    void responseLength_noBody_isMinusOne_evenIfTheLengthIsKnown() {
        // given a HEAD response, which announces the length but has no body
        ServerResponse response = new ServerResponse(200, Result.TEXT_PLAIN, Map.of(), List.of(),
                OptionalLong.of(5), Optional.empty());

        // when / then
        assertThat(NinjaHttpServer.responseLength(response)).isEqualTo(-1);
    }

    private static ServerResponse responseWith(Result.BytesRenderer body) {
        return new ServerResponse(200, Result.TEXT_PLAIN, Map.of(), List.of(),
                OptionalLong.of(body.bytes().length), Optional.of(body));
    }
}
