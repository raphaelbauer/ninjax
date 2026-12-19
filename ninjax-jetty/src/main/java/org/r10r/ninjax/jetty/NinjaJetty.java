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
package org.r10r.ninjax.jetty;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.eclipse.jetty.ee10.servlet.FilterHolder;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.http.HttpException;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.handler.GracefulHandler;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.r10r.ninjax.core.HttpOnly;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.Secure;
import org.r10r.ninjax.core.properties.NinjaProperties;
import org.r10r.ninjax.core.server.NinjaLogo;
import org.r10r.ninjax.core.server.NinjaRequestHandler;
import org.r10r.ninjax.core.server.NinjaServer;
import org.r10r.ninjax.core.server.ServerResponse;
import org.r10r.ninjax.core.server.ServerSettings;

/**
 * HTTP server on top of Jetty 12 (ee10 servlets). Handles requests exactly like NinjaHttpServer, both use the
 * NinjaRequestHandler of ninjax-core. Like there, every request runs on a virtual thread, and requests beyond
 * ninja.http.maxConcurrentRequests get a 503.
 *
 * The constructor starts the server and returns as soon as it accepts requests. See {@link NinjaServer}.
 */
public class NinjaJetty implements NinjaServer {

    private static final Logger logger = Logger.getLogger(NinjaJetty.class.getName());

    private final NinjaRequestHandler ninjaRequestHandler;
    private final ServerSettings settings;
    private final Server server;
    private final ServerConnector connector;
    private final Semaphore requestPermits;

    /**
     * Starts the server and returns as soon as it accepts requests.
     *
     * @throws IllegalStateException if the server can't start, e.g. because the port is already in use
     */
    public NinjaJetty(Router router, NinjaProperties ninjaProperties) {
        this.ninjaRequestHandler = new NinjaRequestHandler(router, ninjaProperties);
        this.settings = ServerSettings.from(ninjaProperties);

        NinjaLogo.print();

        this.requestPermits = new Semaphore(settings.maxConcurrentRequests());

        // Requests run on virtual threads, like on the JDK server: a request that waits for the database does not
        // block one of a few hundred platform threads. The platform threads accept connections and read requests.
        QueuedThreadPool threadPool = new QueuedThreadPool(200, 8);
        threadPool.setVirtualThreadsExecutor(Executors.newVirtualThreadPerTaskExecutor());
        this.server = new Server(threadPool);
        // stops the server on Ctrl+C / SIGTERM. Running requests get the stop timeout to finish.
        server.setStopAtShutdown(true);
        server.setStopTimeout(settings.shutdownGraceSeconds() * 1000);

        this.connector = new ServerConnector(server);
        connector.setPort(settings.port());
        server.addConnector(connector);

        ServletContextHandler context = new ServletContextHandler(ServletContextHandler.NO_SECURITY);
        context.setContextPath("/");
        // Limits the parts of multipart bodies. Urlencoded bodies are parsed by ninjax-core's FormParser.
        context.setMaxFormKeys(settings.maxFormFields());
        context.addFilter(new FilterHolder(new NinjaServletFilter()), "/*", null);
        // lets running requests finish when the server stops (up to the stop timeout)
        server.setHandler(new GracefulHandler(context));

        try {
            server.start();
        } catch (Exception e) {
            stop();
            throw new IllegalStateException("Could not start NinjaJetty on port " + settings.port(), e);
        }
        logger.log(Level.INFO, "NinjaJetty started on port {0}", "" + port());
    }

    @Override
    public int port() {
        return connector.getLocalPort();
    }

    /**
     * Stops accepting new requests. Running requests get up to ninja.http.shutdownGraceSeconds to finish.
     * If another thread is already stopping the server (e.g. the shutdown hook), this waits until it is stopped.
     */
    @Override
    public void stop() {
        if (server.isStopped()) {
            return;
        }
        try {
            server.stop();
            logger.log(Level.INFO, "NinjaJetty stopped");
        } catch (Exception e) {
            throw new IllegalStateException("Could not stop NinjaJetty", e);
        }
    }

    @Override
    public void join() throws InterruptedException {
        server.join();
    }

    public class NinjaServletFilter implements jakarta.servlet.Filter {

        @Override
        public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
                throws IOException, ServletException {
            HttpServletRequest httpServletRequest = (HttpServletRequest) servletRequest;
            HttpServletResponse httpServletResponse = (HttpServletResponse) servletResponse;
            String httpMethod = httpServletRequest.getMethod();

            if (!requestPermits.tryAcquire()) {
                writeResponse(httpServletResponse, NinjaRequestHandler.serviceUnavailableResponse(httpMethod));
                return;
            }
            try {
                var request = new JettyServerRequest(httpServletRequest, settings);
                writeResponse(httpServletResponse, ninjaRequestHandler.handle(request));
            } catch (Throwable t) {
                if (NinjaRequestHandler.isClientAbort(t, httpServletResponse.isCommitted())) {
                    logger.log(Level.FINE, "The client closed the connection before the response was complete", t);
                } else {
                    sendErrorResponse(httpServletResponse, httpMethod, t);
                }
            } finally {
                requestPermits.release();
            }
        }
    }

    private static void sendErrorResponse(HttpServletResponse httpServletResponse, String httpMethod, Throwable t) {
        ServerResponse errorResponse = NinjaJettyHelper.findHttpException(t)
                .map(httpException -> httpExceptionResponse(httpException, httpMethod, t))
                .orElseGet(() -> NinjaRequestHandler.errorResponse(t, httpMethod));
        try {
            httpServletResponse.reset(); // drop status, headers and buffered body of the failed response
            writeResponse(httpServletResponse, errorResponse);
        } catch (Throwable e) {
            // e.g. when the response was already committed before the error
            logger.log(Level.FINE, "I was not able to send the error response. "
                    + "That may be expected depending on the error", e);
        }
    }

    /**
     * A request Jetty itself rejected (e.g. a chunked multipart upload above the limit) is answered with Jetty's
     * status code. It is a client error, logged at FINE only, so bad requests can't flood the logs.
     */
    private static ServerResponse httpExceptionResponse(HttpException httpException, String httpMethod, Throwable t) {
        logger.log(Level.FINE, "Rejected bad request", t);
        // Jetty does not guarantee a usable code or reason, so fall back to a plain 400.
        int status = httpException.getCode() >= 400 && httpException.getCode() <= 599 ? httpException.getCode() : 400;
        String reason = httpException.getReason() == null ? "Bad request" : httpException.getReason();
        return NinjaRequestHandler.textResponse(status, reason, httpMethod);
    }

    static void writeResponse(HttpServletResponse httpServletResponse, ServerResponse response) throws IOException {
        httpServletResponse.setStatus(response.status());
        httpServletResponse.setContentType(response.contentType());
        response.headers().forEach((name, values) -> values.forEach(value -> httpServletResponse.addHeader(name, value)));
        response.cookies().forEach(cookie ->
                httpServletResponse.addCookie(NinjaJettyHelper.convertNinjaCookieToServletCookie(cookie)));
        // Known size: Content-Length instead of chunked transfer encoding. HEAD responses announce the size of the
        // GET body (RFC 9110).
        response.contentLength().ifPresent(httpServletResponse::setContentLengthLong);
        if (response.body().isPresent()) {
            response.body().get().streamTo(httpServletResponse.getOutputStream());
        }
    }

    public static class NinjaJettyHelper {

        /**
         * Finds a Jetty HttpException (a request Jetty itself rejected, with an HTTP status code)
         * in the throwable or any of its causes.
         *
         * HttpException is the interface of Jetty's HTTP errors, e.g. the "400: bad multipart" of an
         * upload above the limit. Its former implementation BadMessageException is deprecated for removal.
         */
        public static Optional<HttpException> findHttpException(Throwable throwable) {
            Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Throwable t = throwable; t != null && seen.add(t); t = t.getCause()) {
                if (t instanceof HttpException httpException) {
                    return Optional.of(httpException);
                }
            }
            return Optional.empty();
        }

        public static NinjaCookie convertServletCookieToNinjaCookie(Cookie cookie) {
            return new NinjaCookie(
                    cookie.getName(),
                    cookie.getValue(),
                    Optional.ofNullable(cookie.getDomain()),
                    cookie.getMaxAge(),
                    Optional.ofNullable(cookie.getPath()),
                    Secure.ofBoolean(cookie.getSecure()),
                    HttpOnly.ofBoolean(cookie.isHttpOnly()),
                    Optional.empty());
        }

        public static Cookie convertNinjaCookieToServletCookie(NinjaCookie ninjaCookie) {
            ninjaCookie.requireValidForResponse();

            var cookie = new Cookie(ninjaCookie.name(), ninjaCookie.value());
            ninjaCookie.domain().ifPresent(cookie::setDomain);
            cookie.setMaxAge(ninjaCookie.maxAge());
            ninjaCookie.path().ifPresent(cookie::setPath);
            cookie.setSecure(ninjaCookie.secure().toBoolean());
            cookie.setHttpOnly(ninjaCookie.httpOnly().toBoolean());
            // The Servlet API has no dedicated setter. Jetty renders this attribute as "; SameSite=..."
            ninjaCookie.sameSite().ifPresent(sameSite -> cookie.setAttribute("SameSite", sameSite.name()));
            return cookie;
        }

        public static Map<String, List<String>> toParameters(Map<String, String[]> servletParameters) {
            Map<String, List<String>> parameters = new HashMap<>();
            servletParameters.forEach((name, values) -> parameters.put(name, List.of(values)));
            return parameters;
        }

        public static Request.Headers extractHeaders(HttpServletRequest httpServletRequest) {
            Map<String, List<String>> headers = new HashMap<>();
            Enumeration<String> headerNames = httpServletRequest.getHeaderNames();
            while (headerNames.hasMoreElements()) {
                String headerName = headerNames.nextElement();
                headers.put(headerName, Collections.list(httpServletRequest.getHeaders(headerName)));
            }
            return new Request.Headers(headers);
        }
    }
}
