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
import java.util.Optional;

import org.junit.jupiter.api.Test;

class RouteMatchTest {

    private static Router.Route route(String path) {
        // ControllerMethod is irrelevant for matching; a no-op lambda is enough.
        return new Router.Route("GET", path, request -> null, List.of());
    }

    private static Map<String, String> extract(String path, String uri) {
        return route(path).match(uri).orElseThrow();
    }

    @Test
    void simpleParameter_extractsValue() {
        // given
        // when
        Map<String, String> params = extract("/user/{id}", "/user/42");

        // then
        assertThat(params).containsExactly("id", "42");
    }

    @Test
    void regexConstrainedParameter_matchesDigits() {
        // given
        // when
        Map<String, String> params = extract("/api/{id: [0-9]+}", "/api/123");

        // then
        assertThat(params).containsExactly("id", "123");
    }

    @Test
    void regexConstrainedParameter_rejectsNonMatchingUri() {
        // given a route whose regex only accepts digits
        // when the uri does not match the constraint
        Optional<Map<String, String>> params = route("/api/{id: [0-9]+}").match("/api/abc");

        // then the route does not match
        assertThat(params).isEmpty();
    }

    @Test
    void multipleParameters_mapEachNameToItsValue() {
        // given
        // when
        Map<String, String> params =
                extract("/user/{id: [0-9]+}/email/{addr}", "/user/7/email/joe@example.com");

        // then
        assertThat(params).containsExactly("id", "7", "addr", "joe@example.com");
    }

    @Test
    void userRegexWithMultipleCapturingGroups_doesNotBreakExtraction() {
        // given a user regex containing multiple capturing groups (regression for finding #6)
        // when matching a uri that satisfies it
        Map<String, String> params = extract("/api/{id: (a|b)(c|d)}", "/api/ac");

        // then the whole match is bound to the single parameter, with no crash or mismatch
        assertThat(params).containsExactly("id", "ac");
    }

    @Test
    void userRegexWithNestedCapturingGroups_doesNotBreakExtraction() {
        // given a user regex with nested capturing groups
        // when matching a uri that satisfies it
        Map<String, String> params = extract("/api/{id: ((a)(b))}", "/api/ab");

        // then the full match maps to the parameter name
        assertThat(params).containsExactly("id", "ab");
    }

    @Test
    void capturingGroupsAcrossMultipleParameters_keepNamesAligned() {
        // given two parameters where the first carries its own capturing groups
        // when matching
        Map<String, String> params =
                extract("/x/{a: (a|b)(c|d)}/y/{b}", "/x/bd/y/tail");

        // then each name maps to its own segment, unaffected by inner groups
        assertThat(params).containsExactly("a", "bd", "b", "tail");
    }

    @Test
    void routeWithoutParameters_matchesWithEmptyParameters() {
        // when
        Optional<Map<String, String>> params = route("/tasks").match("/tasks");

        // then
        assertThat(params).hasValue(Map.of());
    }

    @Test
    void parameterValues_stayPercentEncoded() {
        // when
        Map<String, String> params = extract("/files/{name}", "/files/my%20file.txt");

        // then decoding happens once, in Request.getPathParameter
        assertThat(params).containsExactly("name", "my%20file.txt");
    }

    @Test
    void literalText_isNoRegex() {
        // given
        Router.Route route = route("/tasks.json");

        // when / then: "." is a dot, not "any character"
        assertThat(route.match("/tasks.json")).hasValue(Map.of());
        assertThat(route.match("/tasksXjson")).isEmpty();
    }

    @Test
    void literalTextWithRegexCharacters_matchesItself() {
        assertThat(route("/c++").match("/c++")).hasValue(Map.of());
        assertThat(route("/c++").match("/cc")).isEmpty();
        assertThat(route("/a|b").match("/a|b")).hasValue(Map.of());
        assertThat(route("/a|b").match("/a")).isEmpty();
        assertThat(route("/$price").match("/$price")).hasValue(Map.of());
        assertThat(route("/files/.*").match("/files/secret.txt")).isEmpty();
        assertThat(route("/x\\E.y").match("/x\\E.y")).hasValue(Map.of()); // "\E" ends Pattern.quote's \Q...\E
    }

    @Test
    void literalTextAroundParameters_isQuoted_andParameterRegexStaysARegex() {
        // given
        Router.Route route = route("/api/v1.0/{id: [0-9]+}.json");

        // when / then
        assertThat(route.match("/api/v1.0/42.json")).hasValue(Map.of("id", "42"));
        assertThat(route.match("/api/v1x0/42.json")).isEmpty();
        assertThat(route.match("/api/v1.0/42xjson")).isEmpty();
        assertThat(route.match("/api/v1.0/abc.json")).isEmpty();
    }
}
