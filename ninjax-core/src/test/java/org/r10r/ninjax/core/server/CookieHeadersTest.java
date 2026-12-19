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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.HttpOnly;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.SameSite;
import org.r10r.ninjax.core.Secure;

class CookieHeadersTest {

    @Test
    void parse_splitsMultiplePairsAndHeadersAndTrims() {
        // given
        List<String> cookieHeaders = List.of("a=1; b=hello;  c = spaced ", "d=2");

        // when
        List<NinjaCookie> cookies = CookieHeaders.parse(cookieHeaders);

        // then
        assertThat(cookies.stream().map(NinjaCookie::name).toList()).containsExactly("a", "b", "c", "d").inOrder();
        assertThat(cookies.stream().map(NinjaCookie::value).toList())
                .containsExactly("1", "hello", "spaced", "2").inOrder();
    }

    @Test
    void parse_skipsPairsWithoutName() {
        // when
        List<NinjaCookie> cookies = CookieHeaders.parse(List.of("=x; ; novalue; a=1"));

        // then
        assertThat(cookies).hasSize(1);
        assertThat(cookies.get(0).name()).isEqualTo("a");
    }

    @Test
    void parse_keepsValuesThatAreNotAllowedInResponses() {
        // given a value with a space, which a Set-Cookie header must not contain
        List<String> cookieHeaders = List.of("a=x y");

        // when
        List<NinjaCookie> cookies = CookieHeaders.parse(cookieHeaders);

        // then the request cookie is passed on, not rejected
        assertThat(cookies.get(0).value()).isEqualTo("x y");
    }

    @Test
    void parse_leavesAttributesEmpty() {
        // when
        NinjaCookie cookie = CookieHeaders.parse(List.of("a=1")).get(0);

        // then
        assertThat(cookie.sameSite()).isEmpty();
        assertThat(cookie.path()).isEmpty();
        assertThat(cookie.domain()).isEmpty();
        assertThat(cookie.maxAge()).isEqualTo(-1);
    }

    @Test
    void toSetCookieHeader_rendersAttributes() {
        // given
        NinjaCookie cookie = new NinjaCookie("sid", "abc", Optional.of("example.com"), 3600, Optional.of("/"),
                Secure.Yes, HttpOnly.Yes, Optional.of(SameSite.Strict));

        // when
        String header = CookieHeaders.toSetCookieHeader(cookie);

        // then
        assertThat(header).isEqualTo("sid=abc; Path=/; Domain=example.com; Max-Age=3600; Secure; HttpOnly; SameSite=Strict");
    }

    @Test
    void toSetCookieHeader_omitsAttributesThatAreNotSet() {
        // when
        String header = CookieHeaders.toSetCookieHeader(NinjaCookie.builder("sid", "abc").build());

        // then
        assertThat(header).isEqualTo("sid=abc");
    }

    @Test
    void toSetCookieHeader_rejectsCookieThatWouldInjectAttributes() {
        // given: built via the canonical constructor, which does not validate
        NinjaCookie cookie = new NinjaCookie("a", "x; Domain=evil.example", Optional.empty(), -1,
                Optional.empty(), Secure.No, HttpOnly.No, Optional.empty());

        // when / then
        assertThrows(IllegalArgumentException.class, () -> CookieHeaders.toSetCookieHeader(cookie));
    }
}
