package org.r10r.ninjax.jetty;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import org.eclipse.jetty.server.Server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.eclipse.jetty.ee10.servlet.FilterHolder;
import org.eclipse.jetty.http.HttpException;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import org.r10r.ninjax.core.properties.NinjaProperties;
import java.util.logging.Level;
import java.util.logging.Logger;

// Imports from ninja-core
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.DefaultResponseHeaders;
import org.r10r.ninjax.core.RouteFinder;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.NinjaSession;
import org.r10r.ninjax.core.FileItem;
import org.r10r.ninjax.core.FilterChain;
import org.r10r.ninjax.core.Secure;
import org.r10r.ninjax.core.HttpOnly;
import org.r10r.ninjax.core.NinjaSessionConverter;
import static org.r10r.ninjax.core.NinjaSessionConverter.NINJA_SESSION_COOKIE_NAME;

public class NinjaJetty {

    private static final Logger logger = Logger.getLogger(NinjaJetty.class.getName());

    public final RouteFinder routeFinder;
    public final NinjaProperties ninjaProperties;

    private final int jettyServerPort;

    // Same property and default as NinjaHttpServer, so both servers enforce the same limit.
    private static final long DEFAULT_MAX_UPLOAD_BYTES = 10L * 1024L * 1024L; // 10 MiB
    private final long maxUploadBytes;
    
    private final NinjaSessionConverter ninjaSessionConverter;

    private static final String NINJA_LOGO
                = """
                      _______  .___ _______        ____.  _____  ____  ___
                      \\      \\ |   |\\      \\      |    | /  _  \\ \\   \\/  /
                      /   |   \\|   |/   |   \\     |    |/  /_\\  \\ \\     /
                     /    |    \\   /    |    \\/\\__|    /    |    \\/     \\
                     \\____|__  /___\\____|__  /\\________\\____|__  /___/\\  \\
                             \\/            \\/                  \\/      \\_/
                """;

    public NinjaJetty(Router router, NinjaProperties ninjaProperties) throws RuntimeException {
        this.routeFinder = new RouteFinder(router);
        this.ninjaProperties = ninjaProperties;

        this.jettyServerPort = ninjaProperties.getInt("ninja.port").orElse(8080);
        this.ninjaSessionConverter = new NinjaSessionConverter(ninjaProperties);
        this.maxUploadBytes = ninjaProperties.getLong("ninja.http.maxUploadBytes").orElse(DEFAULT_MAX_UPLOAD_BYTES);

        try {
            start();
        } catch (Exception exception) {
            throw new RuntimeException(exception);
        }
    }

    public final void start() throws Exception {
        System.out.println(NINJA_LOGO);

        QueuedThreadPool threadPool = new QueuedThreadPool(200, 8);
        Server server = new Server(threadPool);

        ServerConnector connector = new ServerConnector(server);
        connector.setPort(this.jettyServerPort);
        server.addConnector(connector);

        //GzipHandler gzipHandler = new GzipHandler();
        //gzipHandler.setHandler(request);
        //server.setHandler(gzipHandler);
        // Create a ServletContextHandler with request path
        ServletContextHandler request = new ServletContextHandler(ServletContextHandler.NO_SECURITY);
        request.setContextPath("/");
        // Jetty's own default for urlencoded forms is 200 KB. Use the same limit as for everything else.
        request.setMaxFormContentSize((int) Math.min(maxUploadBytes, Integer.MAX_VALUE));

        // Map servlets to the request handler
        server.setHandler(request);

        // Add a simple servlet to the request
        //request.addServlet(new ServletHolder(new HelloServlet()), "/hello");
        request.addFilter(new FilterHolder(new NinjaServletFilter()), "/*", null);

        // Start the server
        server.start();
        server.join();
    }

    public class NinjaServletFilter implements jakarta.servlet.Filter {

        @Override
        public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, jakarta.servlet.FilterChain fc) throws IOException, ServletException {
            HttpServletRequest httpServletRequest = (HttpServletRequest) servletRequest;
            HttpServletResponse httpServletResponse = (HttpServletResponse) servletResponse;

            try {

                var httpMethod = httpServletRequest.getMethod();
                var requestURI = httpServletRequest.getRequestURI();
                var routingResult = routeFinder.getRouteFor(httpMethod, requestURI);

                if (routingResult.isPresent()) {

                    var route = routingResult.get().route();

                    if (httpServletRequest.getContentLengthLong() > maxUploadBytes) {
                        sendPayloadTooLarge(httpServletResponse);
                        return;
                    }

                    List<NinjaCookie> ninjaCookies = httpServletRequest.getCookies() == null
                            ? List.of()
                            : Arrays.stream(httpServletRequest.getCookies())
                                    .map(c -> NinjaJettyHelper.convertServletCookieToNinjaCookie(c))
                                    .toList();

                    var headers = NinjaJettyHelper.extractHeaders(httpServletRequest);

                    var ninjaSessionCookie = ninjaCookies.stream()
                            .filter(c -> c.name().equals(NINJA_SESSION_COOKIE_NAME))
                            .findFirst();

                    Optional<NinjaSession> ninjaSessionInRequest = ninjaSessionCookie
                            .map(c -> ninjaSessionConverter.extractSessionFromCookie(c))
                            .orElseGet(() -> Optional.empty());

                    Request.InputStreamGetter inputStreamGetter = () -> {
                        try {
                            return httpServletRequest.getInputStream();
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    };

                    // Config multpart requests... (params, files etc)
                    if (httpServletRequest.getContentType() != null
                            && httpServletRequest.getContentType().startsWith("multipart/")) {
                        httpServletRequest.setAttribute(
                                "org.eclipse.jetty.multipartConfig",
                                // Without explicit limits Jetty accepts uploads of any size, which lets a
                                // client fill up the temp directory. Content-Length is checked above, these
                                // limits also cover chunked uploads that don't send a Content-Length.
                                new MultipartConfigElement(
                                        System.getProperty("java.io.tmpdir"),
                                        maxUploadBytes,
                                        maxUploadBytes,
                                        0)
                        );
                    }

                    Request.FileItemsGetter fileItemsGetter = (String fieldName) -> {
                        List<FileItem> result = new ArrayList<>();
                        try {
                            Collection<Part> parts = httpServletRequest.getParts();
                            for (Part part : parts) {
                                if (part.getName().equals(fieldName)) {
                                    result.add(new FileItem(
                                            part.getSubmittedFileName(),
                                            part.getContentType(),
                                            part.getSize(),
                                            part.getInputStream()
                                    ));
                                }
                            }
                        } catch (Exception e) {
                            logger.log(Level.SEVERE, "Opsi", e);
                        }
                        return result;
                    };

                    var pathParams = routingResult.get().pathParameters();

                    var parameters = new Request.Parameters(NinjaJettyHelper.toParameters(httpServletRequest.getParameterMap()));

                    var requestBuilder = Request.builder()
                            .httpMethod(httpMethod)
                            .requestPath(requestURI)
                            .pathParameters(pathParams)
                            .inputStreamGetter(inputStreamGetter)
                            .fileItemsGetter(fileItemsGetter)
                            .ninjaCookies(ninjaCookies)
                            .headers(headers)
                            .parameters(parameters)
                            .locale(httpServletRequest.getLocale());
                    ninjaSessionInRequest.ifPresent(requestBuilder::ninjaSession);
                    var request = requestBuilder.build();

                    FilterChain chain = new FilterChain(route.filters(), 0, route.controllerMethod());
                    var result = chain.doFilter(request);

                    var status = result.status();
                    var contentType = result.contentType();

                    httpServletResponse.setContentType(contentType);
                    httpServletResponse.setStatus(status);
                    NinjaJettyHelper.setHeadersOnResponse(httpServletResponse, result.headers());
                    DefaultResponseHeaders.missingIn(result.headers()).forEach(httpServletResponse::setHeader);

                    // That's actually not jetty specific logic...
                    // should live likely somewhere else...
                    switch (result.ninjaSessionState()) {
                        case Result.Exists exists -> {
                            NinjaSession ninjaSessionForResponse = exists.session();
                            var cookie = ninjaSessionConverter.createCookieWithInformationOfNinjaSession(ninjaSessionForResponse);
                            httpServletResponse.addCookie(NinjaJettyHelper.convertNinjaCookieToServletCookie(cookie));
                        }
                        case Result.Remove remove -> {
                            var cookie = ninjaSessionConverter.createCookieToRemoveNinjaSession();
                            httpServletResponse.addCookie(NinjaJettyHelper.convertNinjaCookieToServletCookie(cookie));
                        }
                        case Result.UnknownButDontTouch unknown -> {
                            // Intentionally don't do anything
                        }
                    }

                    for (var ninjaCookie : result.cookies()) {
                        httpServletResponse.addCookie(NinjaJettyHelper.convertNinjaCookieToServletCookie(ninjaCookie));
                    }

                    // HEAD responses carry the same status and headers as GET, but never a body.
                    // Jetty would drop the bytes anyway, so don't render them in the first place.
                    var isHeadRequest = "HEAD".equalsIgnoreCase(httpMethod);
                    if (result.outputStreamRenderer().isPresent()) {
                        var renderer = result.outputStreamRenderer().get();
                        if (renderer instanceof Result.BytesRenderer bytesRenderer) {
                            // Known size: send Content-Length instead of chunked transfer encoding.
                            // A HEAD response announces the length the GET body would have (RFC 9110).
                            httpServletResponse.setContentLength(bytesRenderer.bytes().length);
                        }
                        if (!isHeadRequest) {
                            renderer.streamTo(httpServletResponse.getOutputStream());
                        }
                    }

                } else {
                    var text = "Opsi. Not found";
                    var status = 404;
                    var contentType = "text/plain; charset=utf-8";

                    httpServletResponse.setContentType(contentType);
                    httpServletResponse.setStatus(status);
                    httpServletResponse.getWriter().println(text);
                }

            } catch (Throwable t) {
                Optional<HttpException> httpException = NinjaJettyHelper.findHttpException(t);
                if (httpException.isPresent()) {
                    // Client error (e.g. a chunked multipart upload above the limit): answer with Jetty's
                    // status code and no SEVERE log, so bad requests can't flood the logs.
                    logger.log(Level.FINE, "Rejected bad request", t);
                    trySendHttpException(httpServletResponse, httpException.get());
                    return;
                }
                logger.log(Level.SEVERE, "OMG! Something really bad happened. Time to investigate...", t);

                try {
                    // try to return result. it may not be possible...
                    var text = "Wow. Something really bad happened. Ask the owner of this server if error persists...";
                    var status = 500;
                    var contentType = "text/plain; charset=utf-8";

                    httpServletResponse.setContentType(contentType);
                    httpServletResponse.setStatus(status);
                    httpServletResponse.getWriter().println(text);
                } catch (Throwable e) {
                    logger.log(Level.FINE, "I was not able to send a message via http to the user. That may be expected depending on the error", e);
                }
            }
        }
    }

    private static void trySendHttpException(HttpServletResponse httpServletResponse, HttpException httpException) {
        // Jetty does not guarantee a usable code or reason, so fall back to a plain 400.
        int status = httpException.getCode() >= 400 && httpException.getCode() <= 599 ? httpException.getCode() : 400;
        String reason = httpException.getReason() == null ? "Bad request" : httpException.getReason();
        try {
            httpServletResponse.setContentType("text/plain");
            httpServletResponse.setStatus(status);
            httpServletResponse.getWriter().println(reason);
        } catch (Throwable e) {
            logger.log(Level.FINE, "I was not able to send a message via http to the user. That may be expected depending on the error", e);
        }
    }

    private static void sendPayloadTooLarge(HttpServletResponse httpServletResponse) throws IOException {
        httpServletResponse.setContentType("text/plain");
        httpServletResponse.setStatus(413);
        httpServletResponse.getWriter().println("Payload too large");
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

        public static org.r10r.ninjax.core.NinjaCookie convertServletCookieToNinjaCookie(Cookie cookie) {

            return new org.r10r.ninjax.core.NinjaCookie(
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

            ninjaCookie.domain().ifPresent(d -> cookie.setDomain(d));
            cookie.setMaxAge(ninjaCookie.maxAge());
            ninjaCookie.path().ifPresent(p -> cookie.setPath(p));
            cookie.setSecure(ninjaCookie.secure().toBoolean());
            cookie.setHttpOnly(ninjaCookie.httpOnly().toBoolean());
            // The Servlet API has no dedicated setter. Jetty renders this attribute as "; SameSite=..."
            ninjaCookie.sameSite().ifPresent(s -> cookie.setAttribute("SameSite", s.name()));

            return cookie;
        }

        public static Map<String, List<String>> toParameters(Map<String, String[]> servletParameters) {
            Map<String, List<String>> parameters = new HashMap<>();
            servletParameters.forEach((name, values) -> parameters.put(name, List.of(values)));
            return parameters;
        }

        public static org.r10r.ninjax.core.Request.Headers extractHeaders(HttpServletRequest httpServletRequest) {

            Map<String, List<String>> headersMap = new HashMap<>();

            Enumeration<String> headerNames = httpServletRequest.getHeaderNames();
            while (headerNames.hasMoreElements()) {
                String headerName = headerNames.nextElement();
                List<String> headerValues = new ArrayList<>();
                Enumeration<String> values = httpServletRequest.getHeaders(headerName);
                while (values.hasMoreElements()) {
                    headerValues.add(values.nextElement());
                }
                headersMap.put(headerName, headerValues);
            }

            return new org.r10r.ninjax.core.Request.Headers(headersMap);

        }

        public static void setHeadersOnResponse(HttpServletResponse response, Map<String, List<String>> headers) {
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                String headerName = entry.getKey();
                List<String> values = entry.getValue();
                for (String value : values) {
                    response.addHeader(headerName, value); // Use addHeader for multi-value headers
                    // Use response.setHeader(headerName, value); if you only want the last value per header
                }
            }
        }
    }

}
