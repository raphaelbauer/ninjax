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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.NinjaSessionConverter;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

class NinjaRequestHandlerTest {

    private final NinjaProperties ninjaProperties = new NinjaProperties(Map.of(
            "application.secret", "RHwx0fWz73AlJx1fulfkrYKL5Yo7t8F1H8xUajByE28="));
    private final Router router = new Router();

    @Test
    void isClientAbort_isTrueOnlyForIoExceptionsAfterTheResponseStarted() {
        // a client that went away while the body was written
        assertThat(NinjaRequestHandler.isClientAbort(new IOException("Broken pipe"), true)).isTrue();
        // nothing was sent yet: the client still gets an error response
        assertThat(NinjaRequestHandler.isClientAbort(new IOException("Broken pipe"), false)).isFalse();
        // a bug in a renderer stays an error
        assertThat(NinjaRequestHandler.isClientAbort(new IllegalStateException("bug"), true)).isFalse();
    }

    @Test
    void serviceUnavailableResponse_is503_withoutBodyForHead() {
        // when
        ServerResponse get = NinjaRequestHandler.serviceUnavailableResponse("GET");
        ServerResponse head = NinjaRequestHandler.serviceUnavailableResponse("HEAD");

        // then
        assertThat(get.status()).isEqualTo(503);
        assertThat(get.body()).isPresent();
        assertThat(head.status()).isEqualTo(503);
        assertThat(head.body()).isEmpty();
    }

    @Test
    void handle_unknownRoute_returns404_withoutReadingTheBody() throws Exception {
        // given a request whose body must not be read
        ServerRequest request = new FakeServerRequest("GET", "/unknown") {
            @Override
            public Body readBody() {
                throw new AssertionError("body must not be read for unknown routes");
            }
        };

        // when
        ServerResponse response = handler().handle(request);

        // then
        assertThat(response.status()).isEqualTo(404);
        assertThat(response.contentType()).isEqualTo("text/plain; charset=utf-8");
        assertThat(response.headers()).containsEntry("X-Content-Type-Options", List.of("nosniff"));
        assertThat(bodyOf(response)).isEqualTo("Opsi. Not found");
    }

    @Test
    void handle_pathWithRoutesForOtherMethodsOnly_returns405WithAllowHeader_withoutReadingTheBody() throws Exception {
        // given: a form that only accepts POST, requested with GET
        router.POST("/tasks").with(request -> Result.ok());
        router.PUT("/tasks").with(request -> Result.ok());
        ServerRequest request = new FakeServerRequest("GET", "/tasks") {
            @Override
            public Body readBody() {
                throw new AssertionError("body must not be read without a route");
            }
        };

        // when
        ServerResponse response = handler().handle(request);

        // then
        assertThat(response.status()).isEqualTo(Result.SC_405_METHOD_NOT_ALLOWED);
        assertThat(response.headers()).containsEntry("Allow", List.of("POST, PUT"));
        assertThat(response.headers()).containsEntry("X-Content-Type-Options", List.of("nosniff"));
        assertThat(bodyOf(response)).isEqualTo("Method not allowed");
    }

    @Test
    void handle_headRequestForAPathWithPostOnly_returns405WithoutBody() throws Exception {
        // given
        router.POST("/tasks").with(request -> Result.ok());

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("HEAD", "/tasks"));

        // then
        assertThat(response.status()).isEqualTo(Result.SC_405_METHOD_NOT_ALLOWED);
        assertThat(response.headers()).containsEntry("Allow", List.of("POST"));
        assertThat(response.body()).isEmpty();
    }

    @Test
    void handle_runsTheRouterFiltersBeforeTheRouteFilters_inTheOrderTheyWereAdded() throws Exception {
        // given
        List<String> calls = new ArrayList<>();
        router.filter((request, chain) -> {
            calls.add("router filter 1");
            return chain.doFilter(request);
        });
        router.GET("/").filter((request, chain) -> {
            calls.add("route filter");
            return chain.doFilter(request);
        }).with(request -> {
            calls.add("controller");
            return Result.ok();
        });
        router.filter((request, chain) -> { // added after the route, still runs for it
            calls.add("router filter 2");
            return chain.doFilter(request);
        });

        // when
        handler().handle(new FakeServerRequest("GET", "/"));

        // then
        assertThat(calls).containsExactly("router filter 1", "router filter 2", "route filter", "controller").inOrder();
    }

    @Test
    void handle_routerFilterCanAnswerRightAway() throws Exception {
        // given
        router.filter((request, chain) -> Result.builder().status(Result.SC_403_FORBIDDEN).text("no").build());
        router.GET("/").with(request -> {
            throw new AssertionError("the controller must not run");
        });

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("GET", "/"));

        // then
        assertThat(response.status()).isEqualTo(403);
        assertThat(bodyOf(response)).isEqualTo("no");
    }

    @Test
    void handle_filtersAddedAfterTheHandlerWasCreated_areNotUsed() throws Exception {
        // given
        router.GET("/").with(request -> Result.ok());
        NinjaRequestHandler handler = handler();
        router.filter((request, chain) -> Result.builder().status(Result.SC_403_FORBIDDEN).build());

        // when
        ServerResponse response = handler.handle(new FakeServerRequest("GET", "/"));

        // then: like routes, filters are a snapshot taken when the server starts
        assertThat(response.status()).isEqualTo(200);
    }

    @Test
    void handle_passesTheRequestDataToTheController() throws Exception {
        // given
        AtomicReference<Request> seen = new AtomicReference<>();
        router.POST("/users/{id}").with(request -> {
            seen.set(request);
            return Result.ok();
        });
        FakeServerRequest request = new FakeServerRequest("POST", "/users/42");
        request.headers = new Request.Headers(Map.of("X-Token", List.of("abc"), "Accept-Language", List.of("de-AT")));
        request.cookies = List.of(NinjaCookie.builder("theme", "dark").build());
        request.parameters = Map.of("name", List.of("Alice"));

        // when
        handler().handle(request);

        // then
        Request controllerRequest = seen.get();
        assertThat(controllerRequest.getHttpMethod()).isEqualTo("POST");
        assertThat(controllerRequest.getRequestPath()).isEqualTo("/users/42");
        assertThat(controllerRequest.getPathParameter("id")).hasValue("42");
        assertThat(controllerRequest.getHeaders().get("X-Token")).hasValue("abc");
        assertThat(controllerRequest.getNinjaCookies().get(0).value()).isEqualTo("dark");
        assertThat(controllerRequest.getParameters().get("name")).hasValue("Alice");
        assertThat(controllerRequest.getLocale()).isEqualTo(Locale.of("de", "AT"));
        assertThat(controllerRequest.getRemoteAddress()).isEqualTo("192.0.2.10");
        assertThat(controllerRequest.getNinjaSession()).isEmpty();
    }

    @Test
    void handle_resultHeadersAndCookies_endUpInTheResponse_withDefaultHeaders() throws Exception {
        // given
        router.GET("/").with(request -> Result.builder()
                .status(201)
                .html("<p>hi</p>")
                .addHeader("X-Custom", "yes")
                .addCookie(NinjaCookie.builder("theme", "dark").build())
                .build());

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("GET", "/"));

        // then
        assertThat(response.status()).isEqualTo(201);
        assertThat(response.contentType()).isEqualTo(Result.TEXT_HTML);
        assertThat(response.headers()).containsEntry("X-Custom", List.of("yes"));
        assertThat(response.headers()).containsEntry("X-Content-Type-Options", List.of("nosniff"));
        assertThat(response.cookies()).containsExactly(NinjaCookie.builder("theme", "dark").build());
        assertThat(response.contentLength()).hasValue(9);
        assertThat(bodyOf(response)).isEqualTo("<p>hi</p>");
    }

    @Test
    void handle_headRequest_hasTheLengthOfTheGetBody_butNoBody() throws Exception {
        // given only a GET route, which HEAD falls back to
        router.GET("/").with(request -> Result.ok("hello"));

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("HEAD", "/"));

        // then
        assertThat(response.status()).isEqualTo(200);
        assertThat(response.contentLength()).hasValue(5);
        assertThat(response.body()).isEmpty();
    }

    @Test
    void handle_streamedBody_hasNoContentLength() throws Exception {
        // given
        router.GET("/").with(request -> Result.builder().stream(out -> out.write(1)).build());

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("GET", "/"));

        // then
        assertThat(response.contentLength()).isEmpty();
        assertThat(response.body()).isPresent();
    }

    @Test
    void handle_sessionCookie_isReadIntoTheRequest_andAChangedSessionIsSentBackFirst() throws Exception {
        // given
        NinjaSessionConverter converter = new NinjaSessionConverter(ninjaProperties);
        NinjaCookie sessionCookie = converter.createCookieWithInformationOfNinjaSession(
                new NinjaSession().withValue("user", "alice"));
        router.GET("/").with(request -> Result.builder()
                .withNinjaSession(request.getNinjaSession().orElseThrow().withValue("visits", "2"))
                .addCookie(NinjaCookie.builder("theme", "dark").build())
                .build());
        FakeServerRequest request = new FakeServerRequest("GET", "/");
        request.cookies = List.of(sessionCookie);

        // when
        ServerResponse response = handler().handle(request);

        // then
        assertThat(response.cookies()).hasSize(2);
        NinjaCookie newSessionCookie = response.cookies().get(0);
        assertThat(newSessionCookie.name()).isEqualTo(NinjaSessionConverter.NINJA_SESSION_COOKIE_NAME);
        NinjaSession newSession = converter.extractSessionFromCookie(newSessionCookie).orElseThrow();
        assertThat(newSession.get("user")).hasValue("alice");
        assertThat(newSession.get("visits")).hasValue("2");
        assertThat(response.cookies().get(1).name()).isEqualTo("theme");
    }

    @Test
    void handle_deletedSession_sendsACookieThatRemovesIt() throws Exception {
        // given
        router.GET("/logout").with(request -> Result.builder().deleteNinjaSession().build());

        // when
        ServerResponse response = handler().handle(new FakeServerRequest("GET", "/logout"));

        // then
        assertThat(response.cookies()).hasSize(1);
        assertThat(response.cookies().get(0).name()).isEqualTo(NinjaSessionConverter.NINJA_SESSION_COOKIE_NAME);
        assertThat(response.cookies().get(0).maxAge()).isEqualTo(0);
    }

    @Test
    void handle_tooLargeBody_throwsPayloadTooLarge() {
        // given
        router.POST("/").with(request -> Result.ok());
        ServerRequest request = new FakeServerRequest("POST", "/") {
            @Override
            public Body readBody() throws IOException {
                throw new PayloadTooLargeException("too large");
            }
        };

        // when / then
        assertThrows(PayloadTooLargeException.class, () -> handler().handle(request));
    }

    @Test
    void errorResponse_payloadTooLarge_is413() {
        // given the exception wrapped like a controller has to
        var exception = new UncheckedIOException(new PayloadTooLargeException("too large"));

        // when
        ServerResponse response = NinjaRequestHandler.errorResponse(exception, "POST");

        // then
        assertThat(response.status()).isEqualTo(413);
        assertThat(bodyOf(response)).isEqualTo("Payload too large");
        assertThat(response.headers()).containsEntry("X-Content-Type-Options", List.of("nosniff"));
    }

    @Test
    void errorResponse_anyOtherException_is500() {
        // when
        ServerResponse response = NinjaRequestHandler.errorResponse(new IllegalStateException("bug"), "GET");

        // then
        assertThat(response.status()).isEqualTo(500);
        assertThat(response.contentType()).isEqualTo("text/plain; charset=utf-8");
        assertThat(bodyOf(response)).startsWith("Wow. Something really bad happened.");
    }

    @Test
    void textResponse_forHeadRequest_hasNoBody() {
        // when
        ServerResponse response = NinjaRequestHandler.textResponse(503, "busy", "HEAD");

        // then
        assertThat(response.status()).isEqualTo(503);
        assertThat(response.body()).isEmpty();
    }

    @Test
    void localeOf_picksTheLanguageWithTheHighestWeight() {
        assertThat(localeOf("en;q=0.5, fr-CH, de;q=0.9")).isEqualTo(Locale.of("fr", "CH"));
        assertThat(localeOf("de-DE,de;q=0.9,en;q=0.8")).isEqualTo(Locale.of("de", "DE"));
    }

    @Test
    void localeOf_skipsWildcardsAndRejectedLanguages() {
        assertThat(localeOf("*, de;q=0, it;q=0.5")).isEqualTo(Locale.of("it"));
    }

    @Test
    void localeOf_acceptsUnderscores() {
        assertThat(localeOf("pt_BR")).isEqualTo(Locale.of("pt", "BR"));
    }

    @Test
    void localeOf_missingOrInvalidHeader_isTheDefaultLocale() {
        assertThat(NinjaRequestHandler.localeOf(new Request.Headers())).isEqualTo(Locale.getDefault());
        assertThat(localeOf("")).isEqualTo(Locale.getDefault());
        assertThat(localeOf("*")).isEqualTo(Locale.getDefault());
        assertThat(localeOf("de;q=abc")).isEqualTo(Locale.getDefault());
    }

    private NinjaRequestHandler handler() {
        return new NinjaRequestHandler(router, ninjaProperties);
    }

    private static Locale localeOf(String acceptLanguage) {
        return NinjaRequestHandler.localeOf(new Request.Headers(Map.of("Accept-Language", List.of(acceptLanguage))));
    }

    private static String bodyOf(ServerResponse response) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            response.body().orElseThrow().streamTo(out);
            return out.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A request with no headers, cookies or parameters unless a test sets them.
     */
    private static class FakeServerRequest implements ServerRequest {

        private final String httpMethod;
        private final String rawPath;
        Request.Headers headers = new Request.Headers();
        List<NinjaCookie> cookies = List.of();
        Map<String, List<String>> parameters = Map.of();
        String remoteAddress = "192.0.2.10";

        FakeServerRequest(String httpMethod, String rawPath) {
            this.httpMethod = httpMethod;
            this.rawPath = rawPath;
        }

        @Override
        public String httpMethod() {
            return httpMethod;
        }

        @Override
        public String rawPath() {
            return rawPath;
        }

        @Override
        public Request.Headers headers() {
            return headers;
        }

        @Override
        public List<NinjaCookie> cookies() {
            return cookies;
        }

        @Override
        public String remoteAddress() {
            return remoteAddress;
        }

        @Override
        public Body readBody() throws IOException {
            return new Body(parameters, InputStream::nullInputStream, fieldName -> List.of());
        }
    }
}
