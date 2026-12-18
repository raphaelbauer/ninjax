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
}
