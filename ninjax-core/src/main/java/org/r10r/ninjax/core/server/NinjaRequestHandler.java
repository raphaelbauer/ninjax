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

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.r10r.ninjax.core.DefaultResponseHeaders;
import org.r10r.ninjax.core.FilterChain;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.NinjaFilter;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.NinjaSessionConverter;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.RouteFinder;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Everything between receiving a request and writing the response that does not depend on the server. Both
 * servers (NinjaHttpServer and NinjaJetty) use it, so they behave the same:
 *
 * <ol>
 * <li>find the route (405 if the path has routes for other methods only, 404 if it has none)</li>
 * <li>build the Request: parameters, files, session, locale</li>
 * <li>run the router's filters for every route, the route's own filters and the controller</li>
 * <li>turn the Result into a ServerResponse: default headers, session cookie, no body for HEAD</li>
 * </ol>
 *
 * Exceptions are turned into a response with {@link #errorResponse(Throwable, String)}.
 */
public final class NinjaRequestHandler {

    private static final Logger logger = Logger.getLogger(NinjaRequestHandler.class.getName());

    static final String NOT_FOUND_TEXT = "Opsi. Not found";
    static final String METHOD_NOT_ALLOWED_TEXT = "Method not allowed";
    static final String PAYLOAD_TOO_LARGE_TEXT = "Payload too large";
    static final String INTERNAL_SERVER_ERROR_TEXT
            = "Wow. Something really bad happened. Ask the owner of this server if error persists...";
    static final String SERVICE_UNAVAILABLE_TEXT
            = "Service unavailable. Too many requests right now, please try again.";

    private final RouteFinder routeFinder;
    private final List<NinjaFilter> filtersForEveryRoute;
    private final NinjaSessionConverter ninjaSessionConverter;

    public NinjaRequestHandler(Router router, NinjaProperties ninjaProperties) {
        this.routeFinder = new RouteFinder(router);
        this.filtersForEveryRoute = router.getFilters();
        this.ninjaSessionConverter = new NinjaSessionConverter(ninjaProperties);
    }

    /**
     * Handles one request.
     *
     * @throws IOException if reading the request body fails, e.g. with a PayloadTooLargeException
     */
    public ServerResponse handle(ServerRequest serverRequest) throws IOException {
        String httpMethod = serverRequest.httpMethod();
        Optional<RouteFinder.RouteMatch> routeMatch = routeFinder.getRouteFor(httpMethod, serverRequest.rawPath());
        if (routeMatch.isEmpty()) {
            return notFoundOrMethodNotAllowed(serverRequest.rawPath(), httpMethod);
        }

        Router.Route route = routeMatch.get().route();
        Request request = buildRequest(serverRequest, routeMatch.get().pathParameters());
        Result result = new FilterChain(filtersFor(route), 0, route.controllerMethod()).doFilter(request);

        return toServerResponse(result, httpMethod, sessionCookieFor(result.ninjaSessionState()));
    }

    /**
     * 405 with an "Allow" header if the path has routes for other HTTP methods (RFC 9110), e.g. a GET to a form
     * that only has a POST route. 404 otherwise.
     */
    private ServerResponse notFoundOrMethodNotAllowed(String rawPath, String httpMethod) {
        Set<String> allowedMethods = routeFinder.allowedMethods(rawPath);
        if (allowedMethods.isEmpty()) {
            return textResponse(Result.SC_404_NOT_FOUND, NOT_FOUND_TEXT, httpMethod);
        }
        Result result = Result.builder()
                .status(Result.SC_405_METHOD_NOT_ALLOWED)
                .addHeader("Allow", String.join(", ", allowedMethods))
                .text(METHOD_NOT_ALLOWED_TEXT)
                .build();
        return toServerResponse(result, httpMethod, Optional.empty());
    }

    /**
     * The filters for every route first, then the route's own filters.
     */
    private List<NinjaFilter> filtersFor(Router.Route route) {
        if (filtersForEveryRoute.isEmpty()) {
            return route.filters();
        }
        List<NinjaFilter> filters = new ArrayList<>(filtersForEveryRoute);
        filters.addAll(route.filters());
        return filters;
    }

    private Request buildRequest(ServerRequest serverRequest, Map<String, String> pathParameters) throws IOException {
        Request.Headers headers = serverRequest.headers();
        List<NinjaCookie> cookies = serverRequest.cookies();
        ServerRequest.Body body = serverRequest.readBody();

        Request.Builder requestBuilder = Request.builder()
                .httpMethod(serverRequest.httpMethod())
                .requestPath(serverRequest.rawPath())
                .pathParameters(pathParameters)
                .remoteAddress(serverRequest.remoteAddress())
                .headers(headers)
                .ninjaCookies(cookies)
                .locale(localeOf(headers))
                .parameters(new Request.Parameters(body.parameters()))
                .inputStreamGetter(body.inputStreamGetter())
                .fileItemsGetter(body.fileItemsGetter());
        sessionOf(cookies).ifPresent(requestBuilder::ninjaSession);
        return requestBuilder.build();
    }

    private Optional<NinjaSession> sessionOf(List<NinjaCookie> cookies) {
        return cookies.stream()
                .filter(cookie -> cookie.name().equals(NinjaSessionConverter.NINJA_SESSION_COOKIE_NAME))
                .findFirst()
                .flatMap(ninjaSessionConverter::extractSessionFromCookie);
    }

    private Optional<NinjaCookie> sessionCookieFor(Result.NinjaSessionState ninjaSessionState) {
        return switch (ninjaSessionState) {
            case Result.Exists exists ->
                Optional.of(ninjaSessionConverter.createCookieWithInformationOfNinjaSession(exists.session()));
            case Result.Remove remove ->
                Optional.of(ninjaSessionConverter.createCookieToRemoveNinjaSession());
            case Result.UnknownButDontTouch unknown ->
                Optional.empty();
        };
    }

    /**
     * @return the language with the highest weight in the Accept-Language header, or the JVM's default locale
     */
    static Locale localeOf(Request.Headers headers) {
        Optional<String> acceptLanguage = headers.get("Accept-Language").filter(value -> !value.isBlank());
        if (acceptLanguage.isEmpty()) {
            return Locale.getDefault();
        }
        try {
            // parse(...) sorts the languages by their weight ("q=0.8"), the highest first
            return Locale.LanguageRange.parse(acceptLanguage.get().replace('_', '-')).stream()
                    .filter(range -> range.getWeight() > 0 && !range.getRange().contains("*"))
                    .findFirst()
                    .map(range -> Locale.forLanguageTag(range.getRange()))
                    .orElse(Locale.getDefault());
        } catch (IllegalArgumentException invalidHeader) {
            return Locale.getDefault();
        }
    }

    /**
     * The response for an exception thrown while handling a request: 413 if the request body was too large
     * (a client error, logged at FINE only, so oversized requests can't flood the logs), 500 for everything else.
     */
    public static ServerResponse errorResponse(Throwable throwable, String httpMethod) {
        if (PayloadTooLargeException.isCauseOf(throwable)) {
            logger.log(Level.FINE, "Rejected request body exceeding maxUploadBytes", throwable);
            return textResponse(413, PAYLOAD_TOO_LARGE_TEXT, httpMethod);
        }
        logger.log(Level.SEVERE, "OMG! Something really bad happened. Time to investigate...", throwable);
        return textResponse(Result.SC_500_INTERNAL_SERVER_ERROR, INTERNAL_SERVER_ERROR_TEXT, httpMethod);
    }

    /**
     * Tells a client that went away from a real error. An IOException while the response is already being written
     * almost always means that the client closed the connection (closed browser tab, aborted download). That is
     * no server bug, so the servers log it at FINE only, instead of a SEVERE entry with stack trace per aborted
     * request. Unchecked exceptions (e.g. a JSON serialization error in a renderer) are still real errors.
     *
     * @param responseStarted true if status and headers were already sent
     */
    public static boolean isClientAbort(Throwable throwable, boolean responseStarted) {
        return responseStarted && throwable instanceof IOException;
    }

    /**
     * The response for a request beyond ninja.http.maxConcurrentRequests.
     */
    public static ServerResponse serviceUnavailableResponse(String httpMethod) {
        return textResponse(503, SERVICE_UNAVAILABLE_TEXT, httpMethod);
    }

    /**
     * A plain text response with the default headers, e.g. for errors.
     */
    public static ServerResponse textResponse(int status, String text, String httpMethod) {
        return toServerResponse(Result.builder().status(status).text(text).build(), httpMethod, Optional.empty());
    }

    static ServerResponse toServerResponse(Result result, String httpMethod, Optional<NinjaCookie> sessionCookie) {
        Map<String, List<String>> headers = new LinkedHashMap<>(result.headers());
        DefaultResponseHeaders.missingIn(result.headers()).forEach((name, value) -> headers.put(name, List.of(value)));

        List<NinjaCookie> cookies = new ArrayList<>();
        sessionCookie.ifPresent(cookies::add);
        cookies.addAll(result.cookies());

        Optional<Result.OutputStreamRenderer> body = result.outputStreamRenderer();
        OptionalLong contentLength = OptionalLong.empty();
        if (body.isPresent() && body.get() instanceof Result.BytesRenderer bytesRenderer) {
            contentLength = OptionalLong.of(bytesRenderer.bytes().length);
        }

        // A HEAD response has the status and headers of the GET response, but never a body (RFC 9110).
        if ("HEAD".equalsIgnoreCase(httpMethod)) {
            body = Optional.empty();
        }

        return new ServerResponse(result.status(), result.contentType(), headers, cookies, contentLength, body);
    }
}
