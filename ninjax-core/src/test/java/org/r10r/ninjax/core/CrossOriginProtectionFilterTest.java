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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CrossOriginProtectionFilterTest {

    private final CrossOriginProtectionFilter filter = new CrossOriginProtectionFilter();

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD", "OPTIONS"})
    void safeMethods_alwaysPass(String httpMethod) {
        // given: even a request from another site
        Request request = request(httpMethod, Map.of("Sec-Fetch-Site", "cross-site", "Origin", "https://evil.example"));

        // when / then
        assertThat(filter.isAllowed(request)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void stateChangingMethods_fromAnotherSite_areBlocked(String httpMethod) {
        // given
        Request request = request(httpMethod, Map.of("Sec-Fetch-Site", "cross-site", "Origin", "https://evil.example"));

        // when / then
        assertThat(filter.isAllowed(request)).isFalse();
    }

    @Test
    void secFetchSite_sameOriginAndNone_pass_everythingElseIsBlocked() {
        assertThat(filter.isAllowed(post(Map.of("Sec-Fetch-Site", "same-origin")))).isTrue();
        assertThat(filter.isAllowed(post(Map.of("Sec-Fetch-Site", "none")))).isTrue(); // typed URL, bookmark

        assertThat(filter.isAllowed(post(Map.of("Sec-Fetch-Site", "cross-site")))).isFalse();
        assertThat(filter.isAllowed(post(Map.of("Sec-Fetch-Site", "same-site")))).isFalse(); // another subdomain
        assertThat(filter.isAllowed(post(Map.of("Sec-Fetch-Site", "something-new")))).isFalse();
    }

    @Test
    void secFetchSite_winsOverAMatchingOrigin() {
        // given: Sec-Fetch-Site is the more reliable header
        Request request = post(Map.of("Sec-Fetch-Site", "cross-site",
                "Origin", "http://localhost:8081", "Host", "localhost:8081"));

        // when / then
        assertThat(filter.isAllowed(request)).isFalse();
    }

    @Test
    void withoutSecFetchSite_originWithTheHostOfTheRequest_passes() {
        // given: an older browser
        Request request = post(Map.of("Origin", "http://localhost:8081", "Host", "localhost:8081"));

        // when / then
        assertThat(filter.isAllowed(request)).isTrue();
    }

    @Test
    void withoutSecFetchSite_hostsAreComparedIgnoringCase() {
        assertThat(filter.isAllowed(post(Map.of("Origin", "https://Example.com", "Host", "example.COM")))).isTrue();
    }

    @Test
    void withoutSecFetchSite_otherOrigins_areBlocked() {
        assertThat(filter.isAllowed(post(Map.of("Origin", "https://evil.example", "Host", "localhost:8081"))))
                .isFalse();
        assertThat(filter.isAllowed(post(Map.of("Origin", "http://localhost:9999", "Host", "localhost:8081"))))
                .isFalse(); // another port is another origin
        assertThat(filter.isAllowed(post(Map.of("Origin", "null", "Host", "localhost:8081"))))
                .isFalse(); // sandboxed pages and file:// send "null"
        assertThat(filter.isAllowed(post(Map.of("Origin", "https://evil.example")))).isFalse(); // no Host header
        assertThat(filter.isAllowed(post(Map.of("Origin", "not an origin", "Host", "localhost:8081")))).isFalse();
    }

    @Test
    void requestsWithoutSecFetchSiteAndOrigin_pass_becauseTheyDontComeFromABrowserOnAnotherSite() {
        // given: e.g. curl, a server calling an API, an integration test
        Request request = post(Map.of("Host", "localhost:8081"));

        // when / then
        assertThat(filter.isAllowed(request)).isTrue();
    }

    @Test
    void trustedOrigins_pass_evenIfTheBrowserSaysCrossSite() {
        // given
        CrossOriginProtectionFilter filterWithTrustedOrigin =
                new CrossOriginProtectionFilter(Set.of("https://App.example.com"));

        // when / then
        assertThat(filterWithTrustedOrigin.isAllowed(post(Map.of(
                "Sec-Fetch-Site", "same-site", "Origin", "https://app.example.com")))).isTrue();
        assertThat(filterWithTrustedOrigin.isAllowed(post(Map.of(
                "Sec-Fetch-Site", "cross-site", "Origin", "https://evil.example")))).isFalse();
    }

    @Test
    void trustedOrigins_withPathOrWithoutScheme_areRejectedAtStartup() {
        for (String invalid : List.of("https://app.example.com/", "https://app.example.com/path", "app.example.com",
                "https://app.example.com?x=1", "not an origin")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> new CrossOriginProtectionFilter(Set.of(invalid)));
            assertThat(e).hasMessageThat().contains(invalid);
        }
    }

    @Test
    void doFilter_blockedRequest_returns403_withoutCallingTheController() {
        // given
        AtomicBoolean controllerCalled = new AtomicBoolean(false);
        FilterChain chain = new FilterChain(List.of(), 0, request -> {
            controllerCalled.set(true);
            return Result.ok();
        });

        // when
        Result result = filter.doFilter(post(Map.of("Sec-Fetch-Site", "cross-site")), chain);

        // then
        assertThat(result.status()).isEqualTo(Result.SC_403_FORBIDDEN);
        assertThat(controllerCalled.get()).isFalse();
    }

    @Test
    void doFilter_allowedRequest_continuesTheChain() {
        // given
        FilterChain chain = new FilterChain(List.of(), 0, request -> Result.builder().status(201).build());

        // when
        Result result = filter.doFilter(post(Map.of("Sec-Fetch-Site", "same-origin")), chain);

        // then
        assertThat(result.status()).isEqualTo(201);
    }

    private static Request post(Map<String, String> headers) {
        return request("POST", headers);
    }

    private static Request request(String httpMethod, Map<String, String> headers) {
        Map<String, List<String>> headerLists = new HashMap<>();
        headers.forEach((name, value) -> headerLists.put(name, List.of(value)));
        return Request.builder()
                .httpMethod(httpMethod)
                .requestPath("/tasks")
                .headers(new Request.Headers(headerLists))
                .build();
    }
}
