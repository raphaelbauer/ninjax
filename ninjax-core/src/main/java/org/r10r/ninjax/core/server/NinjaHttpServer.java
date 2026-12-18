package org.r10r.ninjax.core.server;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.r10r.ninjax.core.Router;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * HTTP server on top of the JDK's built-in HttpServer (com.sun.net.httpserver): no Jetty, no Servlet API, no
 * external dependencies. Each request runs on its own virtual thread.
 *
 * The constructor starts the server and returns as soon as it accepts requests. See {@link NinjaServer}.
 *
 * Settings: see {@link ServerSettings}. The two timeouts (ninja.http.maxRequestTimeSeconds and
 * ninja.http.maxResponseTimeSeconds) are enforced by the JDK server itself, which only knows the JVM wide system
 * properties sun.net.httpserver.maxReqTime / maxRspTime (both "no limit" by default). They are read ONCE, when the
 * first JDK HttpServer of the JVM is created, so NinjaHttpServer sets them right before that. If you pass
 * -Dsun.net.httpserver.maxReqTime / maxRspTime yourself, those win.
 */
public class NinjaHttpServer implements NinjaServer {

    private static final Logger logger = Logger.getLogger(NinjaHttpServer.class.getName());

    static final String JDK_MAX_REQUEST_TIME_PROPERTY = "sun.net.httpserver.maxReqTime";
    static final String JDK_MAX_RESPONSE_TIME_PROPERTY = "sun.net.httpserver.maxRspTime";

    private final NinjaRequestHandler ninjaRequestHandler;
    private final ServerSettings settings;
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    // stops the server on Ctrl+C / SIGTERM
    private final Thread shutdownHook = Thread.ofPlatform().unstarted(this::stop);
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private final CountDownLatch stopLatch = new CountDownLatch(1);

    /**
     * Starts the server and returns as soon as it accepts requests.
     *
     * @throws IllegalStateException if the server can't start, e.g. because the port is already in use
     */
    public NinjaHttpServer(Router router, NinjaProperties ninjaProperties) {
        this.ninjaRequestHandler = new NinjaRequestHandler(router, ninjaProperties);
        this.settings = ServerSettings.from(ninjaProperties);

        NinjaLogo.print();

        // Must happen before HttpServer.create(...): the JDK reads these properties only once.
        applyJdkHttpServerTimeouts(settings.maxRequestTimeSeconds(), settings.maxResponseTimeSeconds());

        try {
            this.server = HttpServer.create(new InetSocketAddress(settings.port()), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Could not start NinjaHttpServer on port " + settings.port(), e);
        }
        server.createContext("/", new ConcurrencyLimitHandler(settings.maxConcurrentRequests(), new NinjaHandler()));
        server.setExecutor(executor);
        server.start();
        Runtime.getRuntime().addShutdownHook(shutdownHook);

        logger.log(Level.INFO, "NinjaHttpServer started on port {0} (maxConcurrentRequests={1}, maxReqTime={2}s, maxRspTime={3}s)",
                new Object[]{"" + port(), "" + settings.maxConcurrentRequests(),
                    System.getProperty(JDK_MAX_REQUEST_TIME_PROPERTY), System.getProperty(JDK_MAX_RESPONSE_TIME_PROPERTY)});
    }

    /**
     * Sets the JDK HttpServer request/response timeouts (in seconds, 0 = no limit), unless they were already set
     * via -D. Only has an effect if called before the first JDK HttpServer of this JVM is created.
     */
    static void applyJdkHttpServerTimeouts(long maxRequestTimeSeconds, long maxResponseTimeSeconds) {
        setSystemPropertyIfAbsent(JDK_MAX_REQUEST_TIME_PROPERTY, String.valueOf(maxRequestTimeSeconds));
        setSystemPropertyIfAbsent(JDK_MAX_RESPONSE_TIME_PROPERTY, String.valueOf(maxResponseTimeSeconds));
    }

    static void setSystemPropertyIfAbsent(String key, String value) {
        if (System.getProperty(key) == null) {
            System.setProperty(key, value);
        }
    }

    @Override
    public int port() {
        return server.getAddress().getPort();
    }

    /**
     * Stops accepting new requests. Running requests get up to one second to finish.
     */
    @Override
    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        server.stop(1);
        executor.shutdown();
        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
        } catch (IllegalStateException shutdownInProgress) {
            // stop() is running in the shutdown hook itself
        }
        stopLatch.countDown();
        logger.log(Level.INFO, "NinjaHttpServer stopped");
    }

    @Override
    public void join() throws InterruptedException {
        stopLatch.await();
    }

    private final class NinjaHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) {
            List<Path> tempFilesToDelete = new ArrayList<>();
            try {
                ServerRequest request = new JdkServerRequest(exchange, tempFilesToDelete, settings);
                writeResponse(exchange, ninjaRequestHandler.handle(request));
            } catch (Throwable t) {
                ServerResponse errorResponse = NinjaRequestHandler.errorResponse(t, exchange.getRequestMethod());
                try {
                    exchange.getResponseHeaders().clear(); // drop headers of the failed response
                    writeResponse(exchange, errorResponse);
                } catch (Throwable e) {
                    // e.g. when the response headers were already sent before the error
                    logger.log(Level.FINE, "I was not able to send the error response. "
                            + "That may be expected depending on the error", e);
                }
            } finally {
                for (Path tempFile : tempFilesToDelete) {
                    try {
                        Files.deleteIfExists(tempFile);
                    } catch (IOException e) {
                        logger.log(Level.WARNING, "Could not delete temp file " + tempFile, e);
                    }
                }
                exchange.close();
            }
        }
    }

    static void writeResponse(HttpExchange exchange, ServerResponse response) throws IOException {
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", response.contentType());
        response.headers().forEach((name, values) -> values.forEach(value -> headers.add(name, value)));
        response.cookies().forEach(cookie -> headers.add("Set-Cookie", CookieHeaders.toSetCookieHeader(cookie)));

        exchange.sendResponseHeaders(response.status(), responseLength(response));
        if (response.body().isPresent()) {
            try (OutputStream out = exchange.getResponseBody()) {
                response.body().get().streamTo(out);
            }
        }
    }

    /**
     * The length argument of HttpExchange.sendResponseHeaders: -1 means "no body", 0 means "chunked" (length not
     * known in advance). So a known length of 0 must be sent as -1. HEAD responses must use -1 as well: with a
     * length >= 0 the JDK server logs a warning and throws, because no body is written.
     */
    static long responseLength(ServerResponse response) {
        if (response.body().isEmpty()) {
            return -1;
        }
        if (response.contentLength().isEmpty()) {
            return 0;
        }
        long length = response.contentLength().getAsLong();
        return length == 0 ? -1 : length;
    }
}
